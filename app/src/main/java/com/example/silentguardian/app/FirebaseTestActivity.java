package com.example.silentguardian.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.silentguardian.app.R;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

public class FirebaseTestActivity extends AppCompatActivity {

    private TextView statusText;
    private Button testButton;
    private Button loginButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_firebase_test);

        statusText = findViewById(R.id.statusText);
        testButton = findViewById(R.id.testButton);
        loginButton = findViewById(R.id.loginButton);

        testButton.setOnClickListener(v -> testFirebaseConnection());
        loginButton.setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
        
        // Test connection on startup
        testFirebaseConnection();
    }

    private void testFirebaseConnection() {
        statusText.setText("Testing Firebase connection...");
        
        try {
            // Test Firebase App initialization
            FirebaseApp app = FirebaseApp.getInstance();
            statusText.append("\n✅ Firebase App: " + app.getName());
            
            // Test Firebase Auth
            FirebaseAuth auth = FirebaseAuth.getInstance();
            statusText.append("\n✅ Firebase Auth: " + (auth != null ? "Connected" : "Failed"));
            
            // Test Firebase Database
            FirebaseDatabase database = FirebaseDatabase.getInstance();
            DatabaseReference ref = database.getReference("test");
            statusText.append("\n✅ Firebase Database: " + (ref != null ? "Connected" : "Failed"));
            
            // Test write to database
            ref.setValue("test_value_" + System.currentTimeMillis())
                .addOnSuccessListener(aVoid -> {
                    statusText.append("\n✅ Database Write: Success");
                    Toast.makeText(this, "Firebase connection successful!", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    statusText.append("\n❌ Database Write: " + e.getMessage());
                    Toast.makeText(this, "Firebase connection failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
                
        } catch (Exception e) {
            statusText.append("\n❌ Error: " + e.getMessage());
            Toast.makeText(this, "Firebase error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
