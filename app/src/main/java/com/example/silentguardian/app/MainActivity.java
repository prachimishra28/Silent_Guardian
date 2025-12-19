package com.example.silentguardian.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Check if user is logged in with enhanced persistence
        FirebaseAuth mAuth = FirebaseAuth.getInstance();
        
        // Enable offline persistence for better user experience
        FirebaseDatabase.getInstance().setPersistenceEnabled(true);
        
        // Check authentication state with listener for real-time updates
        mAuth.addAuthStateListener(new FirebaseAuth.AuthStateListener() {
            @Override
            public void onAuthStateChanged(@NonNull FirebaseAuth firebaseAuth) {
                FirebaseUser currentUser = firebaseAuth.getCurrentUser();
                
                if (currentUser != null) {
                    // User is logged in, check if email is verified
                    if (currentUser.isEmailVerified()) {
                        // Email verified, go to dashboard
                        startActivity(new Intent(MainActivity.this, DashboardActivity.class));
                        finish();
                    } else {
                        // Email not verified, show verification dialog
                        showEmailVerificationDialog(currentUser);
                    }
                } else {
                    // User not logged in, go to login
                    startActivity(new Intent(MainActivity.this, LoginActivity.class));
                    finish();
                }
            }
        });
    }
    
    private void showEmailVerificationDialog(FirebaseUser user) {
        new android.app.AlertDialog.Builder(this)
            .setTitle("Email Verification Required")
            .setMessage("Please verify your email address (" + user.getEmail() + ") before continuing. Check your inbox and click the verification link.")
            .setPositiveButton("Resend Verification", (dialog, which) -> {
                user.sendEmailVerification()
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            Toast.makeText(MainActivity.this, "Verification email sent!", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, "Failed to send verification email", Toast.LENGTH_SHORT).show();
                        }
                    });
            })
            .setNegativeButton("Go to Login", (dialog, which) -> {
                FirebaseAuth.getInstance().signOut();
                startActivity(new Intent(this, LoginActivity.class));
                finish();
            })
            .setCancelable(false)
            .show();
    }
}