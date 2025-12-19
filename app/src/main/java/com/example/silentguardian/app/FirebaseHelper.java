package com.example.silentguardian.app;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Map;

public class FirebaseHelper {

    private static final String TAG = "FirebaseHelper";
    
    public static DatabaseReference db() {
        return FirebaseDatabase.getInstance().getReference();
    }

    public static void safeSet(@NonNull DatabaseReference ref, @NonNull Object value, @NonNull String debugMsg) {
        ref.setValue(value)
            .addOnSuccessListener(aVoid -> Log.d(TAG, "OK: " + debugMsg))
            .addOnFailureListener(e -> Log.e(TAG, "ERR: " + debugMsg + ": " + e.getMessage()));
    }

    public static void safeUpdate(@NonNull DatabaseReference ref, @NonNull Map<String, Object> updates, @NonNull String debugMsg) {
        ref.updateChildren(updates)
            .addOnSuccessListener(aVoid -> Log.d(TAG, "OK: " + debugMsg))
            .addOnFailureListener(e -> Log.e(TAG, "ERR: " + debugMsg + ": " + e.getMessage()));
    }
}


