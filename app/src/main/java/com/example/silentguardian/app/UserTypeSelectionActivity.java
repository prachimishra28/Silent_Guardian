package com.example.silentguardian.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

public class UserTypeSelectionActivity extends AppCompatActivity {

    private CardView parentCard, childCard;
    private FirebaseAuth mAuth;
    private DatabaseReference databaseReference;
    private String userEmail, userPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_type_selection);

        // Get user data from intent
        userEmail = getIntent().getStringExtra("email");
        userPassword = getIntent().getStringExtra("password");

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();

        // Initialize views
        parentCard = findViewById(R.id.parentCard);
        childCard = findViewById(R.id.childCard);

        // Set click listeners
        parentCard.setOnClickListener(v -> selectUserType("parent"));
        childCard.setOnClickListener(v -> selectUserType("child"));
    }

    private void selectUserType(String userType) {
        // Show confirmation dialog
        String title = userType.equals("parent") ? "👩‍👧 Parent Account" : "🧒 Child Account";
        String message = userType.equals("parent") 
            ? "You'll be able to monitor your child's location and receive safety alerts."
            : "You'll be able to share your location and send SOS alerts to your parents.";

        new android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message + "\n\nIs this correct?")
            .setPositiveButton("Yes, Continue", (dialog, which) -> {
                // Store user type and proceed (no re-creation)
                storeUserTypeAndProceed(userType);
            })
            .setNegativeButton("Go Back", null)
            .show();
    }

    private void storeUserTypeAndProceed(String userType) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            // Fallback: try to sign in with provided credentials (from Register flow)
            if (userEmail != null && userPassword != null && !userEmail.isEmpty() && !userPassword.isEmpty()) {
                mAuth.signInWithEmailAndPassword(userEmail, userPassword)
                    .addOnCompleteListener(task -> {
                        FirebaseUser signedIn = mAuth.getCurrentUser();
                        if (task.isSuccessful() && signedIn != null) {
                            persistTypeAndNavigate(signedIn, userType);
                        } else {
                            Toast.makeText(this, "Please login again to continue", Toast.LENGTH_LONG).show();
                            startActivity(new Intent(this, LoginActivity.class));
                            finish();
                        }
                    });
                return;
            } else {
                Toast.makeText(this, "Please login again to continue", Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, LoginActivity.class));
                finish();
                return;
            }
        }

        persistTypeAndNavigate(user, userType);
    }

    private void persistTypeAndNavigate(FirebaseUser user, String userType) {
        // Store user type in SharedPreferences
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        prefs.edit()
            .putString("user_type", userType)
            .putString("user_email", user.getEmail())
            .apply();

        // Store/merge user data in Firebase
        storeUserDataInFirebase(user, userType);

        // Navigate
        navigateToDashboard(userType);
    }

    private void storeUserDataInFirebase(FirebaseUser user, String userType) {
        String userId = user.getUid();
        
        // Create user profile
        java.util.Map<String, Object> userData = new java.util.HashMap<>();
        userData.put("email", user.getEmail());
        userData.put("user_type", userType);
        userData.put("role", userType); // mirror key per requirement
        userData.put("created_at", System.currentTimeMillis());
        userData.put("is_active", true);
        userData.put("last_seen", System.currentTimeMillis());
        
        // Add type-specific data
        if (userType.equals("parent")) {
            userData.put("children_count", 0);
            userData.put("notifications_enabled", true);
        } else {
            userData.put("parent_linked", false);
            userData.put("location_sharing_enabled", true);
            userData.put("sos_enabled", true);
        }
        
        // Initialize statistics
        java.util.Map<String, Object> statistics = new java.util.HashMap<>();
        statistics.put("sos_count", 0);
        statistics.put("location_shares", 0);
        statistics.put("evidence_count", 0);
        statistics.put("daily_distance", 0.0);
        userData.put("statistics", statistics);

        // Save to Firebase
        databaseReference.child("users").child(userId).setValue(userData)
            .addOnSuccessListener(aVoid -> {
                if ("child".equals(userType)) {
                    // Generate 6-char invite code based on UID and init parentUID
                    String inviteCode = generateInviteCodeFromUid(userId);
                    java.util.Map<String, Object> extra = new java.util.HashMap<>();
                    extra.put("inviteCode", inviteCode);
                    extra.put("role", "child");
                    extra.put("parentUID", null);
                    databaseReference.child("users").child(userId).updateChildren(extra);
                    databaseReference.child("invite_codes").child(inviteCode).setValue(userId);
                } else if ("parent".equals(userType)) {
                    // Ensure role is stored for parent
                    databaseReference.child("users").child(userId).child("role").setValue("parent");
                }
            })
            .addOnFailureListener(e -> {
                android.util.Log.e("UserTypeSelection", "Failed to store user profile: " + e.getMessage());
            });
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

    private void navigateToDashboard(String userType) {
        Intent intent;
        
        if (userType.equals("parent")) {
            // Navigate to parent dashboard
            intent = new Intent(this, ParentDashboardActivity.class);
        } else {
            // Navigate to child dashboard
            intent = new Intent(this, ChildDashboardActivity.class);
        }
        
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}
