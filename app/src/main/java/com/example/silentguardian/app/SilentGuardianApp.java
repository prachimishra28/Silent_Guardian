package com.example.silentguardian.app;

import android.app.Application;

import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.FirebaseApp;

public class SilentGuardianApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        
        // Apply theme before anything else
        ThemeManager.applyTheme(this);
        
        try {
            FirebaseApp.initializeApp(this);
        } catch (Exception ignored) { }
        // Enable disk persistence before any database usage
        try {
            FirebaseDatabase.getInstance().setPersistenceEnabled(true);
        } catch (Exception ignored) {
            // If already enabled, ignore
        }
        
        // Create notification channels
        EmergencyNotificationHelper.createNotificationChannels(this);
        EvidenceNotificationHelper.createNotificationChannel(this);
    }
}


