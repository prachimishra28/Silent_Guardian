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
import android.content.SharedPreferences;

public class LoginActivity extends AppCompatActivity {

    EditText email, password;
    Button loginBtn;
    android.widget.CheckBox rememberMeCheck;
    TextView registerLink, forgotPasswordLink;
    FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        loginBtn = findViewById(R.id.loginBtn);
        rememberMeCheck = findViewById(R.id.rememberMeCheck);
        registerLink = findViewById(R.id.registerLink);
        forgotPasswordLink = findViewById(R.id.forgotPasswordLink);
        mAuth = FirebaseAuth.getInstance();

        // Auto-login if Remember Me was enabled and Firebase session exists
        SharedPreferences autoPrefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        boolean isLoggedIn = autoPrefs.getBoolean("isLoggedIn", false);
        if (isLoggedIn && FirebaseAuth.getInstance().getCurrentUser() != null) {
            String savedType = autoPrefs.getString("user_type", "");
            navigateByType(savedType == null || savedType.isEmpty() ? null : savedType);
            return;
        }

        loginBtn.setOnClickListener(v -> {
            String userEmail = email.getText().toString().trim();
            String userPassword = password.getText().toString().trim();

            if (userEmail.isEmpty() || userPassword.isEmpty()) {
                Toast.makeText(this, "Fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            // Test Firebase connection first
            if (mAuth == null) {
                Toast.makeText(this, "Firebase not initialized. Please check your internet connection.", Toast.LENGTH_LONG).show();
                return;
            }

            loginBtn.setEnabled(false);
            loginBtn.setText("Logging in...");

            mAuth.signInWithEmailAndPassword(userEmail, userPassword)
                    .addOnCompleteListener(task -> {
                        loginBtn.setEnabled(true);
                        loginBtn.setText("Login");
                        
                        if (task.isSuccessful()) {
                            Toast.makeText(this, "Login Successful", Toast.LENGTH_SHORT).show();

                            // Decide destination based on user_type from prefs or Firebase
                            SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
                            String userType = prefs.getString("user_type", "");

                            // Persist Remember Me choice
                            boolean remember = rememberMeCheck != null && rememberMeCheck.isChecked();
                            SharedPreferences.Editor editor = prefs.edit();
                            editor.putBoolean("isLoggedIn", remember);
                            editor.apply();

                            if (userType == null || userType.isEmpty()) {
                                // Fetch from Realtime Database and persist for next time
                                com.google.firebase.auth.FirebaseUser current = mAuth.getCurrentUser();
                                if (current != null) {
                                    com.google.firebase.database.FirebaseDatabase.getInstance().getReference()
                                            .child("users")
                                            .child(current.getUid())
                                            .child("user_type")
                                            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                                                @Override
                                                public void onDataChange(@androidx.annotation.NonNull com.google.firebase.database.DataSnapshot snapshot) {
                                                    String fetchedType = snapshot.getValue(String.class);
                                                    SharedPreferences.Editor editorType = prefs.edit();
                                                    if (fetchedType != null) {
                                                        editorType.putString("user_type", fetchedType).apply();
                                                    }
                                                    navigateByType(fetchedType);
                                                }

                                                @Override
                                                public void onCancelled(@androidx.annotation.NonNull com.google.firebase.database.DatabaseError error) {
                                                    navigateByType(null);
                                                }
                                            });
                                } else {
                                    navigateByType(null);
                                }
                            } else {
                                navigateByType(userType);
                            }
                        } else {
                            String errorMessage = "Login Failed";
                            if (task.getException() != null) {
                                String error = task.getException().getMessage();
                                errorMessage += ": " + error;
                                
                                // Provide specific error messages
                                if (error.contains("network")) {
                                    errorMessage = "Network error. Check your internet connection.";
                                } else if (error.contains("user-not-found")) {
                                    errorMessage = "No account found with this email. Please register first.";
                                } else if (error.contains("wrong-password")) {
                                    errorMessage = "Incorrect password. Please try again.";
                                } else if (error.contains("invalid-email")) {
                                    errorMessage = "Please enter a valid email address.";
                                } else if (error.contains("user-disabled")) {
                                    errorMessage = "This account has been disabled.";
                                }
                            }
                            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
                        }
                    })
                    .addOnFailureListener(e -> {
                        loginBtn.setEnabled(true);
                        loginBtn.setText("Login");
                        Toast.makeText(this, "Network error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
        });

        registerLink.setOnClickListener(v -> {
            startActivity(new Intent(LoginActivity.this, RegisterActivity.class));
        });

        forgotPasswordLink.setOnClickListener(v -> {
            String userEmail = email.getText().toString().trim();
            if (userEmail.isEmpty()) {
                Toast.makeText(this, "Please enter your email address first", Toast.LENGTH_SHORT).show();
                return;
            }
            resetPassword(userEmail);
        });
    }

    private void navigateByType(String userType) {
        Intent intent;
        if ("parent".equals(userType)) {
            intent = new Intent(LoginActivity.this, ParentDashboardActivity.class);
        } else if ("child".equals(userType)) {
            intent = new Intent(LoginActivity.this, ChildDashboardActivity.class);
        } else {
            // No type set yet -> ask user now
            intent = new Intent(LoginActivity.this, UserTypeSelectionActivity.class);
        }
        startActivity(intent);
        finish();
    }

    private void resetPassword(String email) {
        android.util.Log.d("LoginActivity", "Attempting to send password reset email to: " + email);
        
        mAuth.sendPasswordResetEmail(email)
            .addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    android.util.Log.d("LoginActivity", "Password reset email sent successfully");
                    Toast.makeText(this, "Password reset email sent to " + email, Toast.LENGTH_LONG).show();
                } else {
                    android.util.Log.e("LoginActivity", "Failed to send reset email: " + task.getException().getMessage());
                    String errorMessage = "Failed to send reset email";
                    if (task.getException() != null) {
                        errorMessage += ": " + task.getException().getMessage();
                    }
                    Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
                }
            });
    }
}
