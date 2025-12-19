package com.example.silentguardian.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.silentguardian.app.R;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

public abstract class BaseActivity extends AppCompatActivity implements NavigationView.OnNavigationItemSelectedListener {

    protected DrawerLayout drawerLayout;
    protected NavigationView navigationView;
    protected Toolbar toolbar;
    protected FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        mAuth = FirebaseAuth.getInstance();
        
        // Firebase persistence is now handled in SilentGuardianApp
        
        // Don't call setupDrawerLayout here - let child activities call it after setContentView
        
        // Initialize user data if needed
        initializeUserData();
    }

    // Abstract method that child activities must implement
    protected abstract void setupDrawerLayout();

    protected void setupNavigationDrawer() {
        try {
            drawerLayout = findViewById(R.id.drawer_layout);
            navigationView = findViewById(R.id.nav_view);
            toolbar = findViewById(R.id.toolbar);

            if (toolbar != null) {
                setSupportActionBar(toolbar);
            }

            if (drawerLayout != null && navigationView != null) {
                ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                    this, drawerLayout, toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close);
                drawerLayout.addDrawerListener(toggle);
                toggle.syncState();

                navigationView.setNavigationItemSelectedListener(this);
                
                // Update navigation header with user info
                updateNavigationHeader();
            }
        } catch (Exception e) {
            // Log error but don't crash
            e.printStackTrace();
        }
    }

    private void updateNavigationHeader() {
        if (navigationView != null) {
            View headerView = navigationView.getHeaderView(0);
            TextView userNameText = headerView.findViewById(R.id.nav_user_name);
            TextView userEmailText = headerView.findViewById(R.id.nav_user_email);

            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                if (userNameText != null) {
                    String displayName = currentUser.getDisplayName();
                    if (displayName != null && !displayName.isEmpty()) {
                        userNameText.setText(displayName);
                    } else {
                        userNameText.setText("Silent Guardian User");
                    }
                }
                if (userEmailText != null) {
                    userEmailText.setText(currentUser.getEmail());
                }
            }
        }
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.nav_dashboard) {
            startActivity(new Intent(this, DashboardActivity.class));
            finish();
        } else if (id == R.id.nav_profile) {
            startActivity(new Intent(this, ProfileActivity.class));
        } else if (id == R.id.nav_emergency_contacts) {
            // Navigate to emergency contacts (could be a separate activity or show in profile)
            Intent intent = new Intent(this, ProfileActivity.class);
            intent.putExtra("open_contacts", true);
            startActivity(intent);
        } else if (id == R.id.nav_evidence) {
            // Navigate to evidence storage
            Intent intent = new Intent(this, DashboardActivity.class);
            intent.putExtra("open_storage", true);
            startActivity(intent);
        } else if (id == R.id.nav_settings) {
            // Navigate to settings (could be a separate activity or show in profile)
            Intent intent = new Intent(this, ProfileActivity.class);
            intent.putExtra("open_settings", true);
            startActivity(intent);
        } else if (id == R.id.nav_help) {
            showHelpDialog();
        } else if (id == R.id.nav_logout) {
            logout();
        }

        if (drawerLayout != null) {
            drawerLayout.closeDrawer(GravityCompat.START);
        }
        return true;
    }

    private void showHelpDialog() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("🆘 Silent Guardian Help")
            .setMessage("SOS Button: Send emergency alerts to your contacts\n\n" +
                       "Fake Call: Trigger a fake incoming call\n\n" +
                       "Location: Share your current location\n\n" +
                       "Audio/Video: Record evidence silently\n\n" +
                       "Live Location: Enable real-time tracking\n\n" +
                       "Profile: Manage your emergency contacts and settings")
            .setPositiveButton("Got it", null)
            .show();
    }

    protected void logout() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Logout", (dialog, which) -> {
                mAuth.signOut();
                startActivity(new Intent(this, LoginActivity.class));
                finishAffinity(); // Clear all activities
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    @Override
    public void onBackPressed() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Update navigation header when returning to activity
        updateNavigationHeader();
    }
    
    private void initializeUserData() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            // Check if user profile exists in Firebase
            DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("users").child(currentUser.getUid());
            userRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    if (!dataSnapshot.exists()) {
                        // Create initial user profile
                        createInitialUserProfile(currentUser);
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    // Handle error silently
                }
            });
        }
    }
    
    private void createInitialUserProfile(FirebaseUser user) {
        DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("users").child(user.getUid());
        
        java.util.Map<String, Object> initialProfile = new java.util.HashMap<>();
        initialProfile.put("name", user.getDisplayName() != null ? user.getDisplayName() : "Silent Guardian User");
        initialProfile.put("email", user.getEmail());
        initialProfile.put("uid", user.getUid());
        initialProfile.put("phone", "");
        initialProfile.put("profile_complete", false);
        initialProfile.put("created_date", System.currentTimeMillis());
        initialProfile.put("last_updated", System.currentTimeMillis());
        
        // Default preferences
        java.util.Map<String, Object> defaultPrefs = new java.util.HashMap<>();
        defaultPrefs.put("auto_sos", false);
        defaultPrefs.put("vibration_alerts", true);
        defaultPrefs.put("location_tracking", true);
        defaultPrefs.put("silent_mode", false);
        defaultPrefs.put("auto_location", true);
        defaultPrefs.put("quick_sos", true);
        defaultPrefs.put("evidence_backup", true);
        initialProfile.put("preferences", defaultPrefs);
        
        // Default emergency contacts
        java.util.Map<String, Object> defaultContacts = new java.util.HashMap<>();
        initialProfile.put("emergency_contacts", defaultContacts);
        
        // Initial statistics
        java.util.Map<String, Object> stats = new java.util.HashMap<>();
        stats.put("sos_count", 0L);
        stats.put("evidence_count", 0L);
        stats.put("location_shares", 0L);
        stats.put("app_usage_time", 0L);
        initialProfile.put("statistics", stats);
        
        userRef.setValue(initialProfile);
    }
}
