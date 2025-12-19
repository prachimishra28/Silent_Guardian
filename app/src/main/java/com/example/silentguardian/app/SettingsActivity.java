package com.example.silentguardian.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.switchmaterial.SwitchMaterial;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class SettingsActivity extends AppCompatActivity {

    private EditText nameEditText, phoneEditText, emailEditText;
    private EditText emergencyContact1EditText, emergencyContact2EditText;
    private Switch locationTrackingSwitch, notificationsSwitch, autoLogoutSwitch;
    private SwitchMaterial themeSystemSwitch;
    private Spinner locationFrequencySpinner;
    private Button saveProfileButton, saveEmergencyContactsButton, saveLocationSettingsButton, saveAppSettingsButton;
    private Button backButton, logoutButton;
    private Button testGeofencingButton, testBatteryButton, testShakeButton, testOfflineSMSButton, testEmergencyRecordingButton;
    private Button themeLightButton, themeDarkButton;
    private TextView themeModeText;

    private FirebaseAuth mAuth;
    private FirebaseFirestore firestore;
    private FirebaseUser currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        currentUser = mAuth.getCurrentUser();

        if (currentUser == null) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initializeViews();
        setupClickListeners();
        loadUserSettings();
    }

    private void initializeViews() {
        // Profile fields
        nameEditText = findViewById(R.id.nameEditText);
        phoneEditText = findViewById(R.id.phoneEditText);
        emailEditText = findViewById(R.id.emailEditText);

        // Emergency contacts
        emergencyContact1EditText = findViewById(R.id.emergencyContact1EditText);
        emergencyContact2EditText = findViewById(R.id.emergencyContact2EditText);

        // Switches
        locationTrackingSwitch = findViewById(R.id.locationTrackingSwitch);
        notificationsSwitch = findViewById(R.id.notificationsSwitch);
        autoLogoutSwitch = findViewById(R.id.autoLogoutSwitch);

        // Spinner
        locationFrequencySpinner = findViewById(R.id.locationFrequencySpinner);
        setupLocationFrequencySpinner();

        // Buttons
        saveProfileButton = findViewById(R.id.saveProfileButton);
        saveEmergencyContactsButton = findViewById(R.id.saveEmergencyContactsButton);
        saveLocationSettingsButton = findViewById(R.id.saveLocationSettingsButton);
        saveAppSettingsButton = findViewById(R.id.saveAppSettingsButton);
        backButton = findViewById(R.id.backButton);
        logoutButton = findViewById(R.id.logoutButton);
        
        // Test buttons
        testGeofencingButton = findViewById(R.id.testGeofencingButton);
        testBatteryButton = findViewById(R.id.testBatteryButton);
        testShakeButton = findViewById(R.id.testShakeButton);
        testOfflineSMSButton = findViewById(R.id.testOfflineSMSButton);
        testEmergencyRecordingButton = findViewById(R.id.testEmergencyRecordingButton);
        
        // Theme controls
        themeSystemSwitch = findViewById(R.id.themeSystemSwitch);
        themeLightButton = findViewById(R.id.themeLightButton);
        themeDarkButton = findViewById(R.id.themeDarkButton);
        themeModeText = findViewById(R.id.themeModeText);

        // Set email (read-only)
        emailEditText.setText(currentUser.getEmail());
        
        // Load and setup theme
        setupThemeControls();
    }

    private void setupLocationFrequencySpinner() {
        String[] frequencies = {"Every 5 seconds", "Every 10 seconds", "Every 30 seconds", "Every minute", "Every 5 minutes"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, frequencies);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        locationFrequencySpinner.setAdapter(adapter);
        locationFrequencySpinner.setSelection(1); // Default to 10 seconds
    }

    private void setupClickListeners() {
        saveProfileButton.setOnClickListener(v -> saveProfile());
        saveEmergencyContactsButton.setOnClickListener(v -> saveEmergencyContacts());
        saveLocationSettingsButton.setOnClickListener(v -> saveLocationSettings());
        saveAppSettingsButton.setOnClickListener(v -> saveAppSettings());
        backButton.setOnClickListener(v -> finish());
        logoutButton.setOnClickListener(v -> logout());
        
        // Test button listeners
        testGeofencingButton.setOnClickListener(v -> testGeofencing());
        testBatteryButton.setOnClickListener(v -> testBatteryAlert());
        testShakeButton.setOnClickListener(v -> testShakeDetection());
        testOfflineSMSButton.setOnClickListener(v -> testOfflineSMS());
        testEmergencyRecordingButton.setOnClickListener(v -> testEmergencyRecording());
        
        // Theme button listeners
        themeSystemSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                ThemeManager.saveThemeMode(this, ThemeManager.THEME_SYSTEM);
                ThemeManager.applyTheme(this, ThemeManager.THEME_SYSTEM);
                updateThemeModeText();
                recreate();
            }
        });
        
        themeLightButton.setOnClickListener(v -> {
            ThemeManager.saveThemeMode(this, ThemeManager.THEME_LIGHT);
            ThemeManager.applyTheme(this, ThemeManager.THEME_LIGHT);
            themeSystemSwitch.setChecked(false);
            updateThemeModeText();
            recreate();
        });
        
        themeDarkButton.setOnClickListener(v -> {
            ThemeManager.saveThemeMode(this, ThemeManager.THEME_DARK);
            ThemeManager.applyTheme(this, ThemeManager.THEME_DARK);
            themeSystemSwitch.setChecked(false);
            updateThemeModeText();
            recreate();
        });
    }
    
    private void setupThemeControls() {
        String currentTheme = ThemeManager.getThemeMode(this);
        
        // Set switch state
        themeSystemSwitch.setChecked(currentTheme.equals(ThemeManager.THEME_SYSTEM));
        
        // Update text
        updateThemeModeText();
    }
    
    private void updateThemeModeText() {
        String mode = ThemeManager.getThemeModeDisplayName(this);
        themeModeText.setText("Current: " + mode);
    }

    private void loadUserSettings() {
        // Load from Firestore
        firestore.collection("users").document(currentUser.getUid()).get()
            .addOnSuccessListener(documentSnapshot -> {
                if (documentSnapshot.exists()) {
                    // Load profile data
                    nameEditText.setText(documentSnapshot.getString("name"));
                    phoneEditText.setText(documentSnapshot.getString("phone"));

                    // Load emergency contacts
                    emergencyContact1EditText.setText(documentSnapshot.getString("emergency_contact_1"));
                    emergencyContact2EditText.setText(documentSnapshot.getString("emergency_contact_2"));

                    // Load location settings
                    locationTrackingSwitch.setChecked(documentSnapshot.getBoolean("location_tracking_enabled") != null ? 
                        documentSnapshot.getBoolean("location_tracking_enabled") : true);
                    
                    String frequency = documentSnapshot.getString("location_frequency");
                    if (frequency != null) {
                        switch (frequency) {
                            case "5s": locationFrequencySpinner.setSelection(0); break;
                            case "10s": locationFrequencySpinner.setSelection(1); break;
                            case "30s": locationFrequencySpinner.setSelection(2); break;
                            case "1m": locationFrequencySpinner.setSelection(3); break;
                            case "5m": locationFrequencySpinner.setSelection(4); break;
                        }
                    }

                    // Load app settings
                    notificationsSwitch.setChecked(documentSnapshot.getBoolean("notifications_enabled") != null ? 
                        documentSnapshot.getBoolean("notifications_enabled") : true);
                    autoLogoutSwitch.setChecked(documentSnapshot.getBoolean("auto_logout_enabled") != null ? 
                        documentSnapshot.getBoolean("auto_logout_enabled") : false);
                }
            })
            .addOnFailureListener(e -> {
                android.util.Log.e("SettingsActivity", "Error loading settings: " + e.getMessage());
                Toast.makeText(this, "Error loading settings", Toast.LENGTH_SHORT).show();
            });
    }

    private void saveProfile() {
        String name = nameEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show();
            return;
        }

        Map<String, Object> profileData = new HashMap<>();
        profileData.put("name", name);
        profileData.put("phone", phone);
        profileData.put("updated_at", System.currentTimeMillis());

        firestore.collection("users").document(currentUser.getUid())
            .update(profileData)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Profile saved successfully", Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Error saving profile: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
    }

    private void saveEmergencyContacts() {
        String contact1 = emergencyContact1EditText.getText().toString().trim();
        String contact2 = emergencyContact2EditText.getText().toString().trim();

        Map<String, Object> emergencyData = new HashMap<>();
        emergencyData.put("emergency_contact_1", contact1);
        emergencyData.put("emergency_contact_2", contact2);
        emergencyData.put("updated_at", System.currentTimeMillis());

        firestore.collection("users").document(currentUser.getUid())
            .update(emergencyData)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Emergency contacts saved successfully", Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Error saving emergency contacts: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
    }

    private void saveLocationSettings() {
        boolean locationTrackingEnabled = locationTrackingSwitch.isChecked();
        String frequency = getLocationFrequency();

        Map<String, Object> locationData = new HashMap<>();
        locationData.put("location_tracking_enabled", locationTrackingEnabled);
        locationData.put("location_frequency", frequency);
        locationData.put("updated_at", System.currentTimeMillis());

        firestore.collection("users").document(currentUser.getUid())
            .update(locationData)
            .addOnSuccessListener(aVoid -> {
                // Save to SharedPreferences for immediate use
                SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
                prefs.edit()
                    .putBoolean("location_tracking_enabled", locationTrackingEnabled)
                    .putString("location_frequency", frequency)
                    .apply();

                Toast.makeText(this, "Location settings saved successfully", Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Error saving location settings: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
    }

    private void saveAppSettings() {
        boolean notificationsEnabled = notificationsSwitch.isChecked();
        boolean autoLogoutEnabled = autoLogoutSwitch.isChecked();

        Map<String, Object> appData = new HashMap<>();
        appData.put("notifications_enabled", notificationsEnabled);
        appData.put("auto_logout_enabled", autoLogoutEnabled);
        appData.put("updated_at", System.currentTimeMillis());

        firestore.collection("users").document(currentUser.getUid())
            .update(appData)
            .addOnSuccessListener(aVoid -> {
                // Save to SharedPreferences for immediate use
                SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
                prefs.edit()
                    .putBoolean("notifications_enabled", notificationsEnabled)
                    .putBoolean("auto_logout_enabled", autoLogoutEnabled)
                    .apply();

                Toast.makeText(this, "App settings saved successfully", Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Error saving app settings: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
    }

    private String getLocationFrequency() {
        int position = locationFrequencySpinner.getSelectedItemPosition();
        switch (position) {
            case 0: return "5s";
            case 1: return "10s";
            case 2: return "30s";
            case 3: return "1m";
            case 4: return "5m";
            default: return "10s";
        }
    }

    private void logout() {
        mAuth.signOut();
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        prefs.edit().clear().apply();

        Intent intent = new Intent(SettingsActivity.this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
    
    // Test methods for new features
    private void testGeofencing() {
        // Add a test geofence
        Intent geofencingIntent = new Intent(this, GeofencingService.class);
        geofencingIntent.setAction("ADD_GEOFENCE");
        geofencingIntent.putExtra("latitude", 37.7749); // San Francisco coordinates
        geofencingIntent.putExtra("longitude", -122.4194);
        geofencingIntent.putExtra("radius", 100.0f);
        geofencingIntent.putExtra("zoneName", "Test Safe Zone");
        geofencingIntent.putExtra("zoneType", "safe");
        startService(geofencingIntent);
        
        Toast.makeText(this, "Test geofence added! Try entering/leaving the test zone.", Toast.LENGTH_LONG).show();
    }
    
    private void testBatteryAlert() {
        // Simulate low battery alert
        Intent batteryIntent = new Intent(this, BatteryMonitoringService.class);
        batteryIntent.setAction("START_BATTERY_MONITORING");
        startService(batteryIntent);
        
        Toast.makeText(this, "Battery monitoring started! Alert will trigger at 15% battery.", Toast.LENGTH_LONG).show();
    }
    
    private void testShakeDetection() {
        // Start shake detection service
        Intent shakeIntent = new Intent(this, ShakeDetectionService.class);
        shakeIntent.setAction("START_SHAKE_DETECTION");
        startService(shakeIntent);
        
        Toast.makeText(this, "Shake detection started! Shake device 3 times rapidly to trigger emergency.", Toast.LENGTH_LONG).show();
    }
    
    private void testOfflineSMS() {
        // Simulate offline state and send test SMS
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        prefs.edit().putBoolean("is_offline", true).apply();
        
        NetworkStateReceiver.sendOfflineEmergencySMS(this, "test");
        
        Toast.makeText(this, "Test offline SMS sent! Check emergency contacts.", Toast.LENGTH_LONG).show();
    }
    
    private void testEmergencyRecording() {
        // Start emergency recording
        Intent recordingIntent = new Intent(this, EmergencyRecordingService.class);
        recordingIntent.setAction("START_EMERGENCY_RECORDING");
        recordingIntent.putExtra("trigger_type", "test");
        startService(recordingIntent);
        
        Toast.makeText(this, "Emergency recording started! Check notification for status.", Toast.LENGTH_LONG).show();
    }
}
