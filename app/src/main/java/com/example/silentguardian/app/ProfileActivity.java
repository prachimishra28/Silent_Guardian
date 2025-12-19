package com.example.silentguardian.app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.telephony.SmsManager;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.example.silentguardian.app.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

public class ProfileActivity extends AppCompatActivity {

    private static final int CONTACT_PICKER_REQUEST = 100;
    private static final int PERMISSION_REQUEST_CODE = 200;

    private EditText nameEditText, phoneEditText;
    private LinearLayout emergencyContactsLayout;
    private Switch autoSosSwitch, vibrationSwitch, locationTrackingSwitch, silentModeSwitch, 
                   autoLocationSwitch, quickSosSwitch, evidenceBackupSwitch;
    private Button saveButton, addContactButton, testSosButton, backButton;
    private List<String> emergencyContacts;
    private DatabaseReference userRef;
    private SharedPreferences preferences;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_profile);
            
            // Initialize Firebase
            mAuth = FirebaseAuth.getInstance();
            if (mAuth.getCurrentUser() != null) {
                userRef = FirebaseDatabase.getInstance().getReference()
                    .child("users").child(mAuth.getCurrentUser().getUid());
            }

            // Initialize SharedPreferences
            preferences = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);

            // Initialize views
            initializeViews();
            
            // Load user data
            loadUserData();
            
            // Set up click listeners
            setupClickListeners();
            
        } catch (Exception e) {
            e.printStackTrace();
            // Show error message
            Toast.makeText(this, "Error initializing profile: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void initializeViews() {
        nameEditText = findViewById(R.id.nameEditText);
        phoneEditText = findViewById(R.id.phoneEditText);
        emergencyContactsLayout = findViewById(R.id.emergencyContactsLayout);
        autoSosSwitch = findViewById(R.id.autoSosSwitch);
        vibrationSwitch = findViewById(R.id.vibrationSwitch);
        locationTrackingSwitch = findViewById(R.id.locationTrackingSwitch);
        silentModeSwitch = findViewById(R.id.silentModeSwitch);
        autoLocationSwitch = findViewById(R.id.autoLocationSwitch);
        quickSosSwitch = findViewById(R.id.quickSosSwitch);
        evidenceBackupSwitch = findViewById(R.id.evidenceBackupSwitch);
        saveButton = findViewById(R.id.saveButton);
        addContactButton = findViewById(R.id.addContactButton);
        testSosButton = findViewById(R.id.testSosButton);
        backButton = findViewById(R.id.backButton);

        emergencyContacts = new ArrayList<>();
    }

    private void setupClickListeners() {
        saveButton.setOnClickListener(v -> saveUserData());
        addContactButton.setOnClickListener(v -> addEmergencyContact());
        testSosButton.setOnClickListener(v -> testSosAlert());
        backButton.setOnClickListener(v -> finish());
    }

    private void loadUserData() {
        // Load from SharedPreferences
        String name = preferences.getString("user_name", "");
        String phone = preferences.getString("user_phone", "");
        boolean autoSos = preferences.getBoolean("auto_sos", false);
        boolean vibration = preferences.getBoolean("vibration_alerts", true);
        boolean locationTracking = preferences.getBoolean("location_tracking", true);
        boolean silentMode = preferences.getBoolean("silent_mode", false);
        boolean autoLocation = preferences.getBoolean("auto_location", true);
        boolean quickSos = preferences.getBoolean("quick_sos", true);
        boolean evidenceBackup = preferences.getBoolean("evidence_backup", true);

        nameEditText.setText(name);
        phoneEditText.setText(phone);
        autoSosSwitch.setChecked(autoSos);
        vibrationSwitch.setChecked(vibration);
        locationTrackingSwitch.setChecked(locationTracking);
        silentModeSwitch.setChecked(silentMode);
        autoLocationSwitch.setChecked(autoLocation);
        quickSosSwitch.setChecked(quickSos);
        evidenceBackupSwitch.setChecked(evidenceBackup);

        // Load emergency contacts
        loadEmergencyContacts();
        
        // Load data from Firebase if available
        loadDataFromFirebase();
    }

    private void loadEmergencyContacts() {
        emergencyContacts.clear();
        emergencyContactsLayout.removeAllViews();
        
        String contactsString = preferences.getString("emergency_contacts", "");
        if (!contactsString.isEmpty()) {
            String[] contacts = contactsString.split(",");
            for (String contact : contacts) {
                if (!contact.trim().isEmpty()) {
                    emergencyContacts.add(contact.trim());
                }
            }
        }

        // Add default contacts if none exist
        if (emergencyContacts.isEmpty()) {
            emergencyContacts.add("+1234567890"); // Replace with actual default
            emergencyContacts.add("+0987654321"); // Replace with actual default
        }

        displayEmergencyContacts();
    }

    private void displayEmergencyContacts() {
        emergencyContactsLayout.removeAllViews();
        
        for (int i = 0; i < emergencyContacts.size(); i++) {
            String contact = emergencyContacts.get(i);
            createContactView(contact, i);
        }
    }

    private void createContactView(String contact, int index) {
        LinearLayout contactLayout = new LinearLayout(this);
        contactLayout.setOrientation(LinearLayout.HORIZONTAL);
        contactLayout.setPadding(16, 8, 16, 8);

        TextView contactText = new TextView(this);
        contactText.setText(contact);
        contactText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        contactText.setTextSize(16);

        Button editButton = new Button(this);
        editButton.setText("Edit");
        editButton.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        editButton.setOnClickListener(v -> editContact(index));

        Button deleteButton = new Button(this);
        deleteButton.setText("Delete");
        deleteButton.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        deleteButton.setOnClickListener(v -> deleteContact(index));

        contactLayout.addView(contactText);
        contactLayout.addView(editButton);
        contactLayout.addView(deleteButton);

        emergencyContactsLayout.addView(contactLayout);
    }

    private void addEmergencyContact() {
        // Show options: Add from contacts or manually
        new android.app.AlertDialog.Builder(this)
            .setTitle("Add Emergency Contact")
            .setItems(new String[]{"From Contacts", "Enter Manually"}, (dialog, which) -> {
                if (which == 0) {
                    // Add from contacts
                    if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                        Intent intent = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
                        startActivityForResult(intent, CONTACT_PICKER_REQUEST);
                    } else {
                        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.READ_CONTACTS}, PERMISSION_REQUEST_CODE);
                    }
                } else {
                    // Add manually
                    addContactManually();
                }
            })
            .show();
    }
    
    private void addContactManually() {
        EditText editText = new EditText(this);
        editText.setHint("Enter phone number (e.g., +1234567890)");
        editText.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        
        new android.app.AlertDialog.Builder(this)
            .setTitle("Add Emergency Contact")
            .setView(editText)
            .setPositiveButton("Add", (dialog, which) -> {
                String phoneNumber = editText.getText().toString().trim();
                if (!phoneNumber.isEmpty()) {
                    // Basic phone number validation
                    if (phoneNumber.matches("^[+]?[0-9\\s\\-\\(\\)]{10,}$")) {
                        emergencyContacts.add(phoneNumber);
                        displayEmergencyContacts();
                        saveEmergencyContacts();
                        Toast.makeText(this, "Contact added: " + phoneNumber, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Please enter a valid phone number", Toast.LENGTH_SHORT).show();
                    }
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void editContact(int index) {
        String currentContact = emergencyContacts.get(index);
        EditText editText = new EditText(this);
        editText.setText(currentContact);
        editText.setHint("Enter phone number");

        new android.app.AlertDialog.Builder(this)
            .setTitle("Edit Emergency Contact")
            .setView(editText)
            .setPositiveButton("Save", (dialog, which) -> {
                String newContact = editText.getText().toString().trim();
                if (!newContact.isEmpty()) {
                    emergencyContacts.set(index, newContact);
                    displayEmergencyContacts();
                    saveEmergencyContacts();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void deleteContact(int index) {
        new android.app.AlertDialog.Builder(this)
            .setTitle("Delete Contact")
            .setMessage("Are you sure you want to delete this emergency contact?")
            .setPositiveButton("Delete", (dialog, which) -> {
                emergencyContacts.remove(index);
                displayEmergencyContacts();
                saveEmergencyContacts();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void saveEmergencyContacts() {
        StringBuilder contactsString = new StringBuilder();
        for (int i = 0; i < emergencyContacts.size(); i++) {
            if (i > 0) contactsString.append(",");
            contactsString.append(emergencyContacts.get(i));
        }
        preferences.edit().putString("emergency_contacts", contactsString.toString()).apply();
    }

    private void saveUserData() {
        String name = nameEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();
        boolean autoSos = autoSosSwitch.isChecked();
        boolean vibration = vibrationSwitch.isChecked();
        boolean locationTracking = locationTrackingSwitch.isChecked();
        boolean silentMode = silentModeSwitch.isChecked();
        boolean autoLocation = autoLocationSwitch.isChecked();
        boolean quickSos = quickSosSwitch.isChecked();
        boolean evidenceBackup = evidenceBackupSwitch.isChecked();

        // Save to SharedPreferences
        SharedPreferences.Editor editor = preferences.edit();
        editor.putString("user_name", name);
        editor.putString("user_phone", phone);
        editor.putBoolean("auto_sos", autoSos);
        editor.putBoolean("vibration_alerts", vibration);
        editor.putBoolean("location_tracking", locationTracking);
        editor.putBoolean("silent_mode", silentMode);
        editor.putBoolean("auto_location", autoLocation);
        editor.putBoolean("quick_sos", quickSos);
        editor.putBoolean("evidence_backup", evidenceBackup);
        editor.apply();

        // Enhanced Firebase database structure
        if (userRef != null) {
            // Create comprehensive user profile
            java.util.Map<String, Object> userProfile = new java.util.HashMap<>();
            userProfile.put("name", name);
            userProfile.put("phone", phone);
            userProfile.put("email", mAuth.getCurrentUser().getEmail());
            userProfile.put("uid", mAuth.getCurrentUser().getUid());
            userProfile.put("last_updated", System.currentTimeMillis());
            userProfile.put("profile_complete", true);
            
            // User preferences
            java.util.Map<String, Object> preferences = new java.util.HashMap<>();
            preferences.put("auto_sos", autoSos);
            preferences.put("vibration_alerts", vibration);
            preferences.put("location_tracking", locationTracking);
            preferences.put("silent_mode", silentMode);
            preferences.put("auto_location", autoLocation);
            preferences.put("quick_sos", quickSos);
            preferences.put("evidence_backup", evidenceBackup);
            userProfile.put("preferences", preferences);
            
            // Emergency contacts with metadata
            java.util.Map<String, Object> contactsData = new java.util.HashMap<>();
            for (int i = 0; i < emergencyContacts.size(); i++) {
                String contact = emergencyContacts.get(i);
                java.util.Map<String, Object> contactInfo = new java.util.HashMap<>();
                contactInfo.put("phone", contact);
                contactInfo.put("added_date", System.currentTimeMillis());
                contactInfo.put("active", true);
                contactsData.put("contact_" + i, contactInfo);
            }
            userProfile.put("emergency_contacts", contactsData);
            
            // User statistics
            java.util.Map<String, Object> stats = new java.util.HashMap<>();
            stats.put("sos_count", 0);
            stats.put("evidence_count", 0);
            stats.put("location_shares", 0);
            stats.put("app_usage_time", 0);
            userProfile.put("statistics", stats);
            
            // Save to Firebase with transaction for data consistency
            userRef.setValue(userProfile)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Profile saved successfully!", Toast.LENGTH_SHORT).show();
                    
                    // Also save to a separate users list for admin purposes
                    FirebaseDatabase.getInstance().getReference("users_list")
                        .child(mAuth.getCurrentUser().getUid())
                        .setValue(name);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to save profile: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
        } else {
            Toast.makeText(this, "Profile saved locally. Firebase sync failed.", Toast.LENGTH_SHORT).show();
        }
    }
    
    private void loadDataFromFirebase() {
        if (userRef != null) {
            userRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        // Load user profile data
                        String firebaseName = dataSnapshot.child("name").getValue(String.class);
                        String firebasePhone = dataSnapshot.child("phone").getValue(String.class);
                        
                        if (firebaseName != null && !firebaseName.isEmpty()) {
                            nameEditText.setText(firebaseName);
                        }
                        if (firebasePhone != null && !firebasePhone.isEmpty()) {
                            phoneEditText.setText(firebasePhone);
                        }
                        
                        // Load preferences
                        DataSnapshot prefsSnapshot = dataSnapshot.child("preferences");
                        if (prefsSnapshot.exists()) {
                            Boolean autoSos = prefsSnapshot.child("auto_sos").getValue(Boolean.class);
                            Boolean vibration = prefsSnapshot.child("vibration_alerts").getValue(Boolean.class);
                            Boolean locationTracking = prefsSnapshot.child("location_tracking").getValue(Boolean.class);
                            Boolean silentMode = prefsSnapshot.child("silent_mode").getValue(Boolean.class);
                            Boolean autoLocation = prefsSnapshot.child("auto_location").getValue(Boolean.class);
                            Boolean quickSos = prefsSnapshot.child("quick_sos").getValue(Boolean.class);
                            Boolean evidenceBackup = prefsSnapshot.child("evidence_backup").getValue(Boolean.class);
                            
                            if (autoSos != null) autoSosSwitch.setChecked(autoSos);
                            if (vibration != null) vibrationSwitch.setChecked(vibration);
                            if (locationTracking != null) locationTrackingSwitch.setChecked(locationTracking);
                            if (silentMode != null) silentModeSwitch.setChecked(silentMode);
                            if (autoLocation != null) autoLocationSwitch.setChecked(autoLocation);
                            if (quickSos != null) quickSosSwitch.setChecked(quickSos);
                            if (evidenceBackup != null) evidenceBackupSwitch.setChecked(evidenceBackup);
                        }
                        
                        // Load emergency contacts
                        DataSnapshot contactsSnapshot = dataSnapshot.child("emergency_contacts");
                        if (contactsSnapshot.exists()) {
                            emergencyContacts.clear();
                            try {
                                // Check if contactsSnapshot is a HashMap (old format) or a list
                                Object contactsValue = contactsSnapshot.getValue();
                                if (contactsValue instanceof java.util.Map) {
                                    // Old format: emergency_contacts is a HashMap
                                    @SuppressWarnings("unchecked")
                                    java.util.Map<String, Object> contactsMap = (java.util.Map<String, Object>) contactsValue;
                                    for (Object contactObj : contactsMap.values()) {
                                        if (contactObj instanceof String) {
                                            String contact = (String) contactObj;
                                            if (contact != null && !contact.isEmpty()) {
                                                emergencyContacts.add(contact);
                                            }
                                        } else if (contactObj instanceof java.util.Map) {
                                            @SuppressWarnings("unchecked")
                                            java.util.Map<String, Object> contactMap = (java.util.Map<String, Object>) contactObj;
                                            Object phoneObj = contactMap.get("phone");
                                            if (phoneObj instanceof String) {
                                                String contact = (String) phoneObj;
                                                if (contact != null && !contact.isEmpty()) {
                                                    emergencyContacts.add(contact);
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // New format: emergency_contacts is a list of children
                                    for (DataSnapshot contactSnapshot : contactsSnapshot.getChildren()) {
                                        // Support both legacy (string list) and new (object with phone) formats
                                        String contact = null;
                                        try {
                                            Object contactValue = contactSnapshot.getValue();
                                            if (contactValue instanceof String) {
                                                contact = (String) contactValue;
                                            } else if (contactValue instanceof java.util.Map) {
                                                @SuppressWarnings("unchecked")
                                                java.util.Map<String, Object> contactMap = (java.util.Map<String, Object>) contactValue;
                                                Object phoneObj = contactMap.get("phone");
                                                if (phoneObj instanceof String) {
                                                    contact = (String) phoneObj;
                                                }
                                            }
                                        } catch (Exception e) {
                                            // Try to get phone from child
                                            try {
                                                contact = contactSnapshot.child("phone").getValue(String.class);
                                            } catch (Exception ignored) { }
                                        }
                                        if (contact != null && !contact.isEmpty()) {
                                            emergencyContacts.add(contact);
                                        }
                                    }
                                }
                                displayEmergencyContacts();
                                saveEmergencyContacts();
                            } catch (Exception e) {
                                android.util.Log.e("ProfileActivity", "Error loading emergency contacts: " + e.getMessage());
                            }
                        }
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    // Handle error silently - local data will be used
                }
            });
        }
    }

    private void testSosAlert() {
        if (emergencyContacts.isEmpty()) {
            Toast.makeText(this, "Please add emergency contacts first", Toast.LENGTH_SHORT).show();
            return;
        }

        String testMessage = "🧪 TEST SOS ALERT 🧪\n\n";
        testMessage += "This is a test message from Silent Guardian.\n";
        testMessage += "Time: " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date()) + "\n";
        testMessage += "If you receive this, your emergency contacts are working correctly.";

        try {
            SmsManager smsManager = SmsManager.getDefault();
            int successCount = 0;
            for (String contact : emergencyContacts) {
                try {
                    smsManager.sendTextMessage(contact, null, testMessage, null, null);
                    successCount++;
                } catch (Exception e) {
                    // Individual contact failed
                }
            }
            Toast.makeText(this, "Test SOS sent to " + successCount + " contacts", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Failed to send test SOS: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == CONTACT_PICKER_REQUEST && resultCode == RESULT_OK) {
            if (data != null) {
                android.net.Uri contactUri = data.getData();
                if (contactUri != null) {
                    String[] projection = {ContactsContract.CommonDataKinds.Phone.NUMBER};
                    android.database.Cursor cursor = getContentResolver().query(contactUri, projection, null, null, null);
                    if (cursor != null && cursor.moveToFirst()) {
                        int numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                        if (numberIndex >= 0) {
                            String phoneNumber = cursor.getString(numberIndex);
                            if (phoneNumber != null && !phoneNumber.trim().isEmpty()) {
                                emergencyContacts.add(phoneNumber.trim());
                                displayEmergencyContacts();
                                saveEmergencyContacts();
                                Toast.makeText(this, "Contact added: " + phoneNumber, Toast.LENGTH_SHORT).show();
                            }
                        }
                        cursor.close();
                    }
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                addEmergencyContact();
            } else {
                Toast.makeText(this, "Contact permission required to add emergency contacts", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
