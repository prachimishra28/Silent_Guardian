package com.example.silentguardian.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingEvent;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class GeofenceBroadcastReceiver extends BroadcastReceiver {

    private static final String TAG = "GeofenceBroadcastReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        GeofencingEvent geofencingEvent = GeofencingEvent.fromIntent(intent);
        if (geofencingEvent.hasError()) {
            Log.e(TAG, "Geofencing error: " + geofencingEvent.getErrorCode());
            return;
        }

        // Get the transition type
        int geofenceTransition = geofencingEvent.getGeofenceTransition();
        List<Geofence> triggeringGeofences = geofencingEvent.getTriggeringGeofences();

        // Check if user is a child
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            Log.d(TAG, "Geofencing notifications only for child accounts");
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Log.e(TAG, "User not authenticated");
            return;
        }

        String userId = currentUser.getUid();
        DatabaseReference databaseReference = FirebaseDatabase.getInstance().getReference();

        for (Geofence geofence : triggeringGeofences) {
            String zoneId = geofence.getRequestId();
            String transitionType = getTransitionString(geofenceTransition);
            
            Log.d(TAG, "Geofence transition: " + transitionType + " for zone: " + zoneId);

            // Get parent UID first, then get geofence details from parent's geofences
            databaseReference.child("users").child(userId).child("parentUID")
                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                    @Override
                    public void onDataChange(com.google.firebase.database.DataSnapshot parentSnapshot) {
                        String parentId = parentSnapshot.getValue(String.class);
                        if (parentId == null || parentId.isEmpty()) {
                            Log.e(TAG, "Child has no parent linked");
                            return;
                        }
                        
                        // Get zone details from parent's geofences
                        databaseReference.child("users").child(parentId).child("geofences").child(zoneId)
                            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                                @Override
                                public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                                    if (dataSnapshot.exists()) {
                                        String zoneName = dataSnapshot.child("zoneName").getValue(String.class);
                                        String zoneType = dataSnapshot.child("zoneType").getValue(String.class);
                                        
                                        if (zoneName != null && zoneType != null) {
                                            handleGeofenceTransition(context, userId, parentId, zoneId, zoneName, zoneType, transitionType);
                                        }
                                    }
                                }
                                
                                @Override
                                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                                    Log.e(TAG, "Error getting geofence details: " + databaseError.getMessage());
                                }
                            });
                    }
                    
                    @Override
                    public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                        Log.e(TAG, "Error getting parent UID: " + databaseError.getMessage());
                    }
                });
        }
    }

    private String getTransitionString(int transitionType) {
        switch (transitionType) {
            case Geofence.GEOFENCE_TRANSITION_ENTER:
                return "ENTER";
            case Geofence.GEOFENCE_TRANSITION_EXIT:
                return "EXIT";
            case Geofence.GEOFENCE_TRANSITION_DWELL:
                return "DWELL";
            default:
                return "UNKNOWN";
        }
    }

    private void handleGeofenceTransition(Context context, String childUserId, String parentId, String zoneId, String zoneName, String zoneType, String transitionType) {
        String message = "";
        String alertType = "";
        
        if ("ENTER".equals(transitionType)) {
            if ("safe".equals(zoneType)) {
                message = "✅ Child entered safe zone: " + zoneName;
                alertType = "safe_zone_enter";
            } else if ("danger".equals(zoneType)) {
                message = "⚠️ Child entered danger zone: " + zoneName;
                alertType = "danger_zone_enter";
            }
        } else if ("EXIT".equals(transitionType)) {
            if ("safe".equals(zoneType)) {
                message = "⚠️ Child left safe zone: " + zoneName;
                alertType = "safe_zone_exit";
            } else if ("danger".equals(zoneType)) {
                message = "✅ Child left danger zone: " + zoneName;
                alertType = "danger_zone_exit";
            }
        }

        if (!message.isEmpty()) {
            // Store alert in Firebase under alerts/{parentUID}/geofenceEvents/{timestamp}
            long timestamp = System.currentTimeMillis();
            storeGeofenceEvent(parentId, childUserId, zoneId, zoneName, zoneType, transitionType, message, alertType, timestamp);
            
            // Send notification to parent
            sendNotificationToParent(context, parentId, message, alertType);
            
            // Log the event
            Log.d(TAG, message);
        }
    }

    private void storeGeofenceEvent(String parentId, String childUserId, String zoneId, String zoneName, String zoneType, String transitionType, String message, String alertType, long timestamp) {
        DatabaseReference databaseReference = FirebaseDatabase.getInstance().getReference();
        
        Map<String, Object> eventData = new HashMap<>();
        eventData.put("childUserId", childUserId);
        eventData.put("zoneId", zoneId);
        eventData.put("zoneName", zoneName);
        eventData.put("zoneType", zoneType);
        eventData.put("transitionType", transitionType);
        eventData.put("message", message);
        eventData.put("alertType", alertType);
        eventData.put("timestamp", timestamp);
        eventData.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date(timestamp)));
        eventData.put("time", new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(timestamp)));
        eventData.put("status", "active");
        
        // Store in alerts/{parentUID}/geofenceEvents/{timestamp}
        databaseReference.child("alerts")
            .child(parentId)
            .child("geofenceEvents")
            .child(String.valueOf(timestamp))
            .setValue(eventData);
        
        Log.d(TAG, "Geofence event stored for parent: " + parentId);
    }

    private void sendNotificationToParent(Context context, String parentId, String message, String alertType) {
        DatabaseReference databaseReference = FirebaseDatabase.getInstance().getReference();
        
        // Create notification data
        Map<String, Object> notificationData = new HashMap<>();
        notificationData.put("to", parentId);
        notificationData.put("title", "Silent Guardian - Zone Alert");
        notificationData.put("body", message);
        notificationData.put("alertType", alertType);
        notificationData.put("timestamp", System.currentTimeMillis());
        notificationData.put("priority", "high");
        
        // Store notification in Firebase (parent can read it)
        databaseReference.child("notifications")
            .child(parentId)
            .child(String.valueOf(System.currentTimeMillis()))
            .setValue(notificationData);
        
        Log.d(TAG, "Notification sent to parent: " + parentId);
    }
}
