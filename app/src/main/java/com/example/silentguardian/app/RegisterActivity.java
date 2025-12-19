package com.example.silentguardian.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.silentguardian.app.R;
import com.google.firebase.auth.FirebaseAuth;

public class RegisterActivity extends AppCompatActivity {

    EditText email, password;
    Button registerBtn;
    TextView loginLink;
    FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        registerBtn = findViewById(R.id.registerBtn);
        loginLink = findViewById(R.id.loginLink);
        mAuth = FirebaseAuth.getInstance();

        registerBtn.setOnClickListener(v -> {
            String userEmail = email.getText().toString().trim();
            String userPassword = password.getText().toString().trim();

            if (userEmail.isEmpty() || userPassword.isEmpty()) {
                Toast.makeText(this, "Fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            if (userPassword.length() < 6) {
                Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show();
                return;
            }

            // Test Firebase connection first
            if (mAuth == null) {
                Toast.makeText(this, "Firebase not initialized. Please check your internet connection.", Toast.LENGTH_LONG).show();
                return;
            }

            registerBtn.setEnabled(false);
            registerBtn.setText("Registering...");

            mAuth.createUserWithEmailAndPassword(userEmail, userPassword)
                    .addOnCompleteListener(task -> {
                        registerBtn.setEnabled(true);
                        registerBtn.setText("Register");
                        
                        if (task.isSuccessful()) {
                            Toast.makeText(this, "Registration Successful", Toast.LENGTH_SHORT).show();
                            // Navigate to user type selection instead of login
                            Intent intent = new Intent(RegisterActivity.this, UserTypeSelectionActivity.class);
                            intent.putExtra("email", userEmail);
                            intent.putExtra("password", userPassword);
                            startActivity(intent);
                            finish();
                        } else {
                            String errorMessage = "Registration Failed";
                            if (task.getException() != null) {
                                String error = task.getException().getMessage();
                                errorMessage += ": " + error;
                                
                                // Provide specific error messages
                                if (error.contains("network")) {
                                    errorMessage = "Network error. Check your internet connection.";
                                } else if (error.contains("email-already-in-use")) {
                                    errorMessage = "This email is already registered. Try logging in instead.";
                                } else if (error.contains("invalid-email")) {
                                    errorMessage = "Please enter a valid email address.";
                                } else if (error.contains("weak-password")) {
                                    errorMessage = "Password is too weak. Use at least 6 characters.";
                                }
                            }
                            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
                        }
                    })
                    .addOnFailureListener(e -> {
                        registerBtn.setEnabled(true);
                        registerBtn.setText("Register");
                        Toast.makeText(this, "Network error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
        });

        loginLink.setOnClickListener(v -> {
            startActivity(new Intent(RegisterActivity.this, LoginActivity.class));
        });
    }
}
