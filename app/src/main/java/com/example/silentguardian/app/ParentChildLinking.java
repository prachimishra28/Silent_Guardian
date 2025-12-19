package com.example.silentguardian.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class ParentChildLinking {

    private static final String INVITE_CODE_PREFIX = "SG";
    private static final int INVITE_CODE_LENGTH = 6;
    
    private FirebaseAuth mAuth;
    private DatabaseReference databaseReference;
    private Context context;

    public ParentChildLinking(Context context) {
        this.context = context;
        this.mAuth = FirebaseAuth.getInstance();
        this.databaseReference = FirebaseDatabase.getInstance().getReference();
    }

    public interface LinkingCallback {
        void onSuccess(String message);
        void onError(String error);
    }

    // Generate invite code for parent
    public void generateParentInviteCode(LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String userId = currentUser.getUid();
        String inviteCode = generateInviteCode();
        
        // Store invite code in Firebase
        Map<String, Object> inviteData = new HashMap<>();
        inviteData.put("code", inviteCode);
        inviteData.put("parent_id", userId);
        inviteData.put("parent_email", currentUser.getEmail());
        inviteData.put("created_at", System.currentTimeMillis());
        inviteData.put("is_active", true);
        inviteData.put("used_by", null);

        databaseReference.child("invite_codes").child(inviteCode).setValue(inviteData)
            .addOnSuccessListener(aVoid -> {
                // Store in user's profile
                databaseReference.child("users").child(userId).child("invite_code").setValue(inviteCode);
                callback.onSuccess("Your invite code: " + inviteCode);
            })
            .addOnFailureListener(e -> callback.onError("Failed to generate invite code: " + e.getMessage()));
    }

    // Child connects to parent using email or invite code
    public void connectChildToParent(String emailOrCode, LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String childId = currentUser.getUid();
        
        if (emailOrCode.contains("@")) {
            // It's an email address
            connectByEmail(emailOrCode, childId, callback);
        } else {
            // It's an invite code
            connectByInviteCode(emailOrCode, childId, callback);
        }
    }

    private void connectByEmail(String parentEmail, String childId, LinkingCallback callback) {
        // Find parent by email
        databaseReference.child("users").orderByChild("email").equalTo(parentEmail)
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                            String parentId = snapshot.getKey();
                            String userType = snapshot.child("user_type").getValue(String.class);
                            
                            if ("parent".equals(userType)) {
                                // Create parent-child relationship
                                createParentChildRelationship(parentId, childId, callback);
                                return;
                            }
                        }
                        callback.onError("No parent account found with this email");
                    } else {
                        callback.onError("No account found with this email");
                    }
                }

                @Override
                public void onCancelled(DatabaseError databaseError) {
                    callback.onError("Database error: " + databaseError.getMessage());
                }
            });
    }

    private void connectByInviteCode(String inviteCode, String childId, LinkingCallback callback) {
        databaseReference.child("invite_codes").child(inviteCode)
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        String parentId = dataSnapshot.child("parent_id").getValue(String.class);
                        Boolean isActive = dataSnapshot.child("is_active").getValue(Boolean.class);
                        String usedBy = dataSnapshot.child("used_by").getValue(String.class);
                        
                        if (parentId != null && Boolean.TRUE.equals(isActive) && usedBy == null) {
                            // Mark invite code as used
                            databaseReference.child("invite_codes").child(inviteCode)
                                .child("used_by").setValue(childId);
                            
                            // Create parent-child relationship
                            createParentChildRelationship(parentId, childId, callback);
                        } else if (usedBy != null) {
                            callback.onError("This invite code has already been used");
                        } else {
                            callback.onError("Invalid or expired invite code");
                        }
                    } else {
                        callback.onError("Invalid invite code");
                    }
                }

                @Override
                public void onCancelled(DatabaseError databaseError) {
                    callback.onError("Database error: " + databaseError.getMessage());
                }
            });
    }

    private void createParentChildRelationship(String parentId, String childId, LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        // Add child to parent's children list
        Map<String, Object> childData = new HashMap<>();
        childData.put("name", currentUser.getDisplayName() != null ? currentUser.getDisplayName() : "Child");
        childData.put("email", currentUser.getEmail());
        childData.put("child_id", childId);
        childData.put("connected_at", System.currentTimeMillis());
        childData.put("is_active", true);

        databaseReference.child("users").child(parentId).child("children").child(childId)
            .setValue(childData)
            .addOnSuccessListener(aVoid -> {
                // Add parent to child's parent list
                Map<String, Object> parentData = new HashMap<>();
                parentData.put("parent_id", parentId);
                parentData.put("connected_at", System.currentTimeMillis());
                parentData.put("is_active", true);

                databaseReference.child("users").child(childId).child("parent")
                    .setValue(parentData)
                    .addOnSuccessListener(aVoid1 -> {
                        // Update child's parent_linked status
                        databaseReference.child("users").child(childId)
                            .child("parent_linked").setValue(true);
                        
                        // Update parent's children count
                        databaseReference.child("users").child(parentId)
                            .child("children_count").getRef()
                            .runTransaction(new com.google.firebase.database.Transaction.Handler() {
                                @Override
                                public com.google.firebase.database.Transaction.Result doTransaction(com.google.firebase.database.MutableData mutableData) {
                                    Long currentCount = mutableData.getValue(Long.class);
                                    if (currentCount == null) {
                                        mutableData.setValue(1L);
                                    } else {
                                        mutableData.setValue(currentCount + 1);
                                    }
                                    return com.google.firebase.database.Transaction.success(mutableData);
                                }
                                
                                @Override
                                public void onComplete(com.google.firebase.database.DatabaseError databaseError, boolean committed, com.google.firebase.database.DataSnapshot dataSnapshot) {
                                    // Transaction completed
                                }
                            });
                        
                        callback.onSuccess("Successfully connected to parent!");
                    })
                    .addOnFailureListener(e -> callback.onError("Failed to link to parent: " + e.getMessage()));
            })
            .addOnFailureListener(e -> callback.onError("Failed to link to parent: " + e.getMessage()));
    }

    // Check if child is connected to a parent
    public void checkParentConnection(LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String childId = currentUser.getUid();
        
        databaseReference.child("users").child(childId).child("parent")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        String parentId = dataSnapshot.child("parent_id").getValue(String.class);
                        Boolean isActive = dataSnapshot.child("is_active").getValue(Boolean.class);
                        
                        if (parentId != null && Boolean.TRUE.equals(isActive)) {
                            callback.onSuccess("Connected to parent");
                        } else {
                            callback.onError("Not connected to parent");
                        }
                    } else {
                        callback.onError("Not connected to parent");
                    }
                }

                @Override
                public void onCancelled(DatabaseError databaseError) {
                    callback.onError("Database error: " + databaseError.getMessage());
                }
            });
    }

    // Get parent's invite code
    public void getParentInviteCode(LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String userId = currentUser.getUid();
        
        databaseReference.child("users").child(userId).child("invite_code")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        String inviteCode = dataSnapshot.getValue(String.class);
                        callback.onSuccess("Your invite code: " + inviteCode);
                    } else {
                        callback.onError("No invite code found. Generate one first.");
                    }
                }

                @Override
                public void onCancelled(DatabaseError databaseError) {
                    callback.onError("Database error: " + databaseError.getMessage());
                }
            });
    }

    private String generateInviteCode() {
        Random random = new Random();
        StringBuilder code = new StringBuilder(INVITE_CODE_PREFIX);
        
        for (int i = 0; i < INVITE_CODE_LENGTH; i++) {
            code.append(random.nextInt(10));
        }
        
        return code.toString();
    }
}
