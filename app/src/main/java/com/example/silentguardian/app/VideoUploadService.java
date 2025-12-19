package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import android.content.SharedPreferences;

import java.io.FileNotFoundException;
import java.io.InputStream;

public class VideoUploadService extends Service {

    private static final String TAG = "VideoUploadService";
    private static final String CHANNEL_ID = "video_upload_channel";
    private static final int NOTIFICATION_ID = 1001;

    private FirebaseStorage storage;
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;

    @Override
    public void onCreate() {
        super.onCreate();
        storage = FirebaseStorage.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
        mAuth = FirebaseAuth.getInstance();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String videoUriString = intent.getStringExtra("videoUri");
            String userId = intent.getStringExtra("userId");

            if (videoUriString == null || userId == null) {
                Log.e(TAG, "Missing videoUri or userId");
                stopSelf();
                return START_NOT_STICKY;
            }

            Uri videoUri = Uri.parse(videoUriString);
            uploadVideo(videoUri, userId);
        }

        return START_NOT_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Video Upload Service",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Uploading video evidence to Firebase");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void uploadVideo(Uri videoUri, String userId) {
        // Show uploading notification
        Notification notification = createUploadNotification("Uploading video...", 0);
        startForeground(NOTIFICATION_ID, notification);

        try {
            // Generate storage path: evidence/{childUID}/video_{timestamp}.mp4
            String timestamp = String.valueOf(System.currentTimeMillis());
            String fileName = "video_" + timestamp + ".mp4";
            StorageReference storageRef = storage.getReference();
            StorageReference videoRef = storageRef.child("evidence").child(userId).child(fileName);
            
            Log.d(TAG, "Uploading video to: evidence/" + userId + "/" + fileName);

            // Get file input stream
            InputStream stream = getContentResolver().openInputStream(videoUri);
            if (stream == null) {
                Log.e(TAG, "Failed to open input stream");
                updateNotification("Upload failed: Cannot read video file", 0, true);
                stopSelf();
                return;
            }

            // Upload file
            UploadTask uploadTask = videoRef.putStream(stream);

            uploadTask.addOnProgressListener(taskSnapshot -> {
                long bytesTransferred = taskSnapshot.getBytesTransferred();
                long totalBytes = taskSnapshot.getTotalByteCount();
                int progress = (int) ((100 * bytesTransferred) / totalBytes);
                updateNotification("Uploading video... " + progress + "%", progress, false);
            });

            uploadTask.addOnSuccessListener(new OnSuccessListener<UploadTask.TaskSnapshot>() {
                @Override
                public void onSuccess(UploadTask.TaskSnapshot taskSnapshot) {
                    // Get download URL
                    videoRef.getDownloadUrl().addOnSuccessListener(new OnSuccessListener<Uri>() {
                        @Override
                        public void onSuccess(Uri downloadUri) {
                            String downloadUrl = downloadUri.toString();
                            String timeString = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                                .format(new java.util.Date(System.currentTimeMillis()));
                            
                            // Store URL in Realtime Database under users/{childUID}/evidence/{timestamp}
                            java.util.Map<String, Object> evidenceData = new java.util.HashMap<>();
                            evidenceData.put("url", downloadUrl);
                            evidenceData.put("timestamp", timeString);

                            databaseReference.child("users").child(userId).child("evidence").child(timestamp)
                                .setValue(evidenceData)
                                .addOnSuccessListener(aVoid -> {
                                    Log.d(TAG, "Video evidence stored in database at users/" + userId + "/evidence/" + timestamp);
                                    
                                    // Notify parent
                                    notifyParent(userId, downloadUrl, timestamp);
                                    
                                    updateNotification("Upload complete!", 100, true);
                                    
                                    // Send SMS to emergency contacts if offline
                                    sendEmergencySMSIfOffline(userId, downloadUrl);
                                    
                                    stopForeground(true);
                                    stopSelf();
                                })
                                .addOnFailureListener(new OnFailureListener() {
                                    @Override
                                    public void onFailure(@NonNull Exception e) {
                                        Log.e(TAG, "Failed to store evidence in database: " + e.getMessage());
                                        updateNotification("Upload failed: Database error", 0, true);
                                        stopForeground(true);
                                        stopSelf();
                                    }
                                });
                        }
                    }).addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(@NonNull Exception e) {
                            Log.e(TAG, "Failed to get download URL: " + e.getMessage());
                            updateNotification("Upload failed: Cannot get download URL", 0, true);
                            stopForeground(true);
                            stopSelf();
                        }
                    });
                }
            }).addOnFailureListener(new OnFailureListener() {
                @Override
                public void onFailure(@NonNull Exception e) {
                    Log.e(TAG, "Upload failed: " + e.getMessage());
                    updateNotification("Upload failed: " + e.getMessage(), 0, true);
                    stopForeground(true);
                    stopSelf();
                }
            });

        } catch (FileNotFoundException e) {
            Log.e(TAG, "File not found: " + e.getMessage());
            updateNotification("Upload failed: File not found", 0, true);
            stopForeground(true);
            stopSelf();
        } catch (Exception e) {
            Log.e(TAG, "Upload error: " + e.getMessage());
            updateNotification("Upload failed: " + e.getMessage(), 0, true);
            stopForeground(true);
            stopSelf();
        }
    }

    private Notification createUploadNotification(String message, int progress) {
        Intent intent = new Intent(this, ChildDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Uploading Video Evidence")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setProgress(100, progress, false);

        return builder.build();
    }

    private void updateNotification(String message, int progress, boolean isComplete) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Video Upload")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.ic_menu_upload)
                .setOngoing(!isComplete);

            if (!isComplete) {
                builder.setProgress(100, progress, false);
            } else {
                builder.setProgress(0, 0, false);
            }

            manager.notify(NOTIFICATION_ID, builder.build());
        }
    }

    private void notifyParent(String childUserId, String videoUrl, String timestamp) {
        if (childUserId == null || childUserId.isEmpty()) {
            Log.e(TAG, "Child user ID is null, cannot notify parent");
            return;
        }
        
        // Get parentUID from users/{childUID}/parentUID
        databaseReference.child("users").child(childUserId).child("parentUID")
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                    String parentUID = snapshot.getValue(String.class);
                    if (parentUID == null || parentUID.isEmpty()) {
                        Log.d(TAG, "Child has no parent linked, skipping parent notification");
                        return;
                    }
                    
                    // Insert alert under alerts/{parentUID}/{childUID}/latestVideo
                    java.util.Map<String, Object> alertData = new java.util.HashMap<>();
                    alertData.put("latestVideo", videoUrl);
                    alertData.put("timestamp", timestamp);
                    alertData.put("childUID", childUserId);
                    alertData.put("type", "video_evidence");
                    
                    databaseReference.child("alerts")
                        .child(parentUID)
                        .child(childUserId)
                        .child("latestVideo")
                        .setValue(videoUrl)
                        .addOnSuccessListener(aVoid -> {
                            Log.d(TAG, "Parent notification alert created at alerts/" + parentUID + "/" + childUserId + "/latestVideo");
                            
                            // Also store full alert data
                            databaseReference.child("alerts")
                                .child(parentUID)
                                .child(childUserId)
                                .child("video_" + timestamp)
                                .setValue(alertData);
                        })
                        .addOnFailureListener(e -> {
                            Log.e(TAG, "Failed to create parent alert: " + e.getMessage());
                        });
                }
                
                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    Log.e(TAG, "Error getting parent UID: " + error.getMessage());
                }
            });
    }
    
    private void sendEmergencySMSIfOffline(String userId, String videoUrl) {
        // Check if device is offline and send SMS
        try {
            if (NetworkStateReceiver.isDeviceOffline(this)) {
                SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
                String contactsString = prefs.getString("emergency_contacts", "");
                String[] emergencyContacts;
                
                if (contactsString.isEmpty()) {
                    emergencyContacts = new String[]{"+1234567890"}; // Default
                } else {
                    emergencyContacts = contactsString.split(",");
                }
                
                String message = "Emergency! Evidence video recorded. View here (when online): " + videoUrl;
                
                for (String contact : emergencyContacts) {
                    try {
                        android.telephony.SmsManager smsManager = android.telephony.SmsManager.getDefault();
                        smsManager.sendTextMessage(contact, null, message, null, null);
                        Log.d(TAG, "SMS sent to: " + contact);
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to send SMS: " + e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error sending emergency SMS: " + e.getMessage());
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

