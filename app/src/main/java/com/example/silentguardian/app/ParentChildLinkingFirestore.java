package com.example.silentguardian.app;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class ParentChildLinkingFirestore {

    private static final String TAG = "ParentChildLinking";
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private Context context;

    public interface LinkingCallback {
        void onSuccess(String message);
        void onError(String error);
    }

    public ParentChildLinkingFirestore(Context context) {
        this.context = context;
        mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
    }

    public void generateParentInviteCode(LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String userId = currentUser.getUid();
        String userEmail = currentUser.getEmail();
        
        // Generate a unique invite code
        String inviteCode = generateUniqueCode();
        
        // Store invite code in Firebase
        Map<String, Object> inviteData = new HashMap<>();
        inviteData.put("inviteCode", inviteCode);
        inviteData.put("parentId", userId);
        inviteData.put("parentEmail", userEmail);
        inviteData.put("createdAt", System.currentTimeMillis());
        inviteData.put("isActive", true);
        inviteData.put("usedBy", "");
        
        databaseReference.child("invite_codes")
            .child(inviteCode)
            .setValue(inviteData)
            .addOnSuccessListener(aVoid -> {
                String message = "Your invite code: " + inviteCode + "\n\nShare this code with your child to connect them to your account.";
                callback.onSuccess(message);
            })
            .addOnFailureListener(e -> {
                callback.onError("Failed to generate invite code: " + e.getMessage());
            });
    }

    public void connectChildToParent(String emailOrCode, LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String childId = currentUser.getUid();
        String childEmail = currentUser.getEmail();
        
        if (emailOrCode.contains("@")) {
            // It's an email - find parent by email
            connectByEmail(childId, childEmail, emailOrCode, callback);
        } else {
            // It's an invite code
            connectByCode(childId, childEmail, emailOrCode, callback);
        }
    }

    private void connectByEmail(String childId, String childEmail, String parentEmail, LinkingCallback callback) {
        // Find parent by email
        databaseReference.child("users")
            .orderByChild("email")
            .equalTo(parentEmail)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        for (com.google.firebase.database.DataSnapshot snapshot : dataSnapshot.getChildren()) {
                            String parentId = snapshot.getKey();
                            String parentUserType = snapshot.child("userType").getValue(String.class);
                            
                            if ("parent".equals(parentUserType)) {
                                createParentChildLink(parentId, childId, parentEmail, childEmail, callback);
                            } else {
                                callback.onError("Email belongs to a child account, not a parent");
                            }
                            return;
                        }
                        callback.onError("Parent not found with this email");
                    } else {
                        callback.onError("No parent found with this email address");
                    }
                }
                
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                    callback.onError("Error finding parent: " + databaseError.getMessage());
                }
            });
    }

    private void connectByCode(String childId, String childEmail, String inviteCode, LinkingCallback callback) {
        // Find invite code
        databaseReference.child("invite_codes")
            .child(inviteCode)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        String parentId = dataSnapshot.child("parentId").getValue(String.class);
                        String parentEmail = dataSnapshot.child("parentEmail").getValue(String.class);
                        Boolean isActive = dataSnapshot.child("isActive").getValue(Boolean.class);
                        String usedBy = dataSnapshot.child("usedBy").getValue(String.class);
                        
                        if (isActive != null && isActive && (usedBy == null || usedBy.isEmpty())) {
                            // Mark code as used
                            databaseReference.child("invite_codes")
                                .child(inviteCode)
                                .child("usedBy")
                                .setValue(childId);
                            
                            createParentChildLink(parentId, childId, parentEmail, childEmail, callback);
                        } else {
                            callback.onError("Invite code is invalid or already used");
                        }
                    } else {
                        callback.onError("Invalid invite code");
                    }
                }
                
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                    callback.onError("Error validating invite code: " + databaseError.getMessage());
                }
            });
    }

    // New: For parent entering child's invite code stored under users/{child}/inviteCode
    public void linkParentToChildByChildInviteCode(String parentId, String inviteCode, LinkingCallback callback) {
        databaseReference.child("invite_codes").child(inviteCode)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                    if (!dataSnapshot.exists()) {
                        callback.onError("Invalid Code");
                        return;
                    }

                    String childId = dataSnapshot.getValue(String.class);
                    if (childId == null || childId.isEmpty()) {
                        callback.onError("Invalid Code");
                        return;
                    }

                    // Create linkage nodes per requested structure
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("users/" + parentId + "/role", "parent");
                    updates.put("users/" + parentId + "/children/" + childId, true);
                    updates.put("users/" + childId + "/parentUID", parentId);
                    updates.put("users/" + childId + "/role", "child");
                    updates.put("users/" + childId + "/linkedParentAt", System.currentTimeMillis());

                    databaseReference.updateChildren(updates)
                        .addOnSuccessListener(aVoid -> {
                            // Try to fetch child email for confirmation message
                            databaseReference.child("users").child(childId).child("email")
                                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                                        String childEmail = snapshot.getValue(String.class);
                                        callback.onSuccess("Linked child via invite code: " + (childEmail != null ? childEmail : childId));
                                    }

                                    @Override
                                    public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                                        callback.onSuccess("Linked child via invite code.");
                                    }
                                });
                        })
                        .addOnFailureListener(e -> callback.onError("Failed to link via code: " + e.getMessage()));
                }
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                    callback.onError("Firebase Database Error");
                }
            });
    }

    private void createParentChildLink(String parentId, String childId, String parentEmail, String childEmail, LinkingCallback callback) {
        // Create parent-child link
        String linkId = parentId + "_" + childId;
        
        Map<String, Object> linkData = new HashMap<>();
        linkData.put("parentId", parentId);
        linkData.put("childId", childId);
        linkData.put("parentEmail", parentEmail);
        linkData.put("childEmail", childEmail);
        linkData.put("createdAt", System.currentTimeMillis());
        linkData.put("isActive", true);
        
        // Store in parent_child_links
        databaseReference.child("parent_child_links")
            .child(linkId)
            .setValue(linkData)
            .addOnSuccessListener(aVoid -> {
                // Also add child to parent's children list
                Map<String, Object> childData = new HashMap<>();
                childData.put("name", childEmail.split("@")[0]); // Use email prefix as name
                childData.put("email", childEmail);
                childData.put("is_active", true);
                childData.put("connected_at", System.currentTimeMillis());
                
                databaseReference.child("users")
                    .child(parentId)
                    .child("children")
                    .child(childId)
                    .setValue(childData)
                    .addOnSuccessListener(aVoid1 -> {
                        // Set parentUID on child (required for child dashboard connection status)
                        databaseReference.child("users")
                            .child(childId)
                            .child("parentUID")
                            .setValue(parentId);
                        
                        // Add simple linking flags as required structure
                        databaseReference.child("users")
                            .child(parentId)
                            .child(childId)
                            .setValue(true);
                        databaseReference.child("users")
                            .child(childId)
                            .child(parentId)
                            .setValue(true);

                        // Store parent phone number for emergency SMS
                        storeParentPhoneNumber(parentId);
                        callback.onSuccess("Successfully connected to parent!");
                    })
                    .addOnFailureListener(e -> {
                        callback.onError("Failed to add child to parent's list: " + e.getMessage());
                    });
            })
            .addOnFailureListener(e -> {
                callback.onError("Failed to create parent-child link: " + e.getMessage());
            });
    }

    private void storeParentPhoneNumber(String parentId) {
        // Get parent's phone number and store it for emergency SMS
        databaseReference.child("users")
            .child(parentId)
            .child("phoneNumber")
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                    String phoneNumber = dataSnapshot.getValue(String.class);
                    if (phoneNumber != null && !phoneNumber.isEmpty()) {
                        NetworkStateReceiver.setParentPhoneNumber(context, phoneNumber);
                    }
                }
                
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                    Log.e(TAG, "Error getting parent phone number: " + databaseError.getMessage());
                }
            });
    }

    public void checkParentConnection(LinkingCallback callback) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("User not authenticated");
            return;
        }

        String userId = currentUser.getUid();
        
        databaseReference.child("parent_child_links")
            .orderByChild("childId")
            .equalTo(userId)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        for (com.google.firebase.database.DataSnapshot snapshot : dataSnapshot.getChildren()) {
                            String parentEmail = snapshot.child("parentEmail").getValue(String.class);
                            Boolean isActive = snapshot.child("isActive").getValue(Boolean.class);
                            
                            if (isActive != null && isActive) {
                                callback.onSuccess("Connected to parent: " + parentEmail);
                                return;
                            }
                        }
                        callback.onError("Parent connection is inactive");
                    } else {
                        callback.onError("Not connected to any parent");
                    }
                }
                
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                    callback.onError("Error checking parent connection: " + databaseError.getMessage());
                }
            });
    }

    private String generateUniqueCode() {
        String characters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        Random random = new Random();
        StringBuilder code = new StringBuilder();
        
        for (int i = 0; i < 8; i++) {
            code.append(characters.charAt(random.nextInt(characters.length())));
        }
        
        return code.toString();
    }
}