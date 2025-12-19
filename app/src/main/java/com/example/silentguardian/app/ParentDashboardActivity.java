package com.example.silentguardian.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ParentDashboardActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final int PERMISSION_REQUEST_CODE = 100;
    
    private MapView mapView;
    private GoogleMap googleMap;
    private RecyclerView childrenRecyclerView;
    private Map<String, Marker> childMarkers = new HashMap<>();
    private TextView childrenCountText;
    private TextView connectionStatusText;
    private TextView connectionDetailText;
    private FloatingActionButton refreshLocationButton, centerMapButton;
    private Button addChildButton;
    private Button dailySummaryButton, profileButton, logoutButton;
    private Button emergencyButton, sosAlertButton;
    private Button refreshChildrenButton;
    private Button geofencingButton;
    
    private FusedLocationProviderClient fusedLocationClient;
    private FirebaseAuth mAuth;
    private DatabaseReference databaseReference;
    private String userId;
    
    private List<ChildInfo> childrenList = new ArrayList<>();
    private ChildrenAdapter childrenAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_parent_dashboard);

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            userId = currentUser.getUid();
        }

        // Initialize location client
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Initialize views
        initializeViews();
        
        // Set up click listeners
        setupClickListeners();
        
        // Request permissions
        requestPermissions();
        
        // Initialize map (with error handling)
        try {
            if (mapView != null) {
                mapView.onCreate(savedInstanceState);
                mapView.getMapAsync(this);
                android.util.Log.d("ParentDashboard", "MapView initialized successfully");
            } else {
                android.util.Log.e("ParentDashboard", "MapView is null");
                showMapError("MapView not found in layout");
            }
        } catch (Exception e) {
            android.util.Log.e("ParentDashboard", "Maps initialization failed: " + e.getMessage());
            showMapError("Maps initialization failed: " + e.getMessage());
        }
        
        // Set up RecyclerView
        setupRecyclerView();
        
        // Load children data
        loadChildrenData();
        
        // Start listening for new evidence from children
        startEvidenceListener();
        
        // Start listening for video alerts
        startVideoAlertListener();
        
        // Initialize notification channels
        NotificationUtils.createNotificationChannels(this);
    }

    private void initializeViews() {
        mapView = findViewById(R.id.mapView);
        // childrenRecyclerView removed from layout - keeping null for backward compatibility
        childrenRecyclerView = null; // findViewById(R.id.childrenRecyclerView);
        childrenCountText = findViewById(R.id.childrenCountText);
        connectionStatusText = findViewById(R.id.connectionStatusText);
        connectionDetailText = findViewById(R.id.connectionDetailText);
        refreshLocationButton = findViewById(R.id.refreshLocationButton);
        centerMapButton = findViewById(R.id.centerMapButton);
        addChildButton = findViewById(R.id.addChildButton);
        dailySummaryButton = findViewById(R.id.dailySummaryButton);
        // settings removed from dashboard UI
        profileButton = findViewById(R.id.profileButton);
        logoutButton = findViewById(R.id.logoutButton);
        
        // New emergency buttons
        emergencyButton = findViewById(R.id.emergencyButton);
        sosAlertButton = findViewById(R.id.sosAlertButton);
        refreshChildrenButton = findViewById(R.id.refreshChildrenButton);
        geofencingButton = findViewById(R.id.geofencingButton);
    }

    private void setupClickListeners() {
        refreshLocationButton.setOnClickListener(v -> refreshChildrenLocations());
        centerMapButton.setOnClickListener(v -> centerMapOnChildren());
        addChildButton.setOnClickListener(v -> showAddChildDialog());
        dailySummaryButton.setOnClickListener(v -> showDailySummary());
        // settings removed from dashboard UI
        profileButton.setOnClickListener(v -> openProfile());
        logoutButton.setOnClickListener(v -> logout());
        
        // New emergency button listeners
        emergencyButton.setOnClickListener(v -> handleEmergency());
        sosAlertButton.setOnClickListener(v -> sendSOSAlert());
        refreshChildrenButton.setOnClickListener(v -> loadChildrenData());
        geofencingButton.setOnClickListener(v -> openGeofencingActivity());
    }

    private void setupRecyclerView() {
        childrenAdapter = new ChildrenAdapter(childrenList, this::onChildSelected);
        if (childrenRecyclerView != null) {
            childrenRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            childrenRecyclerView.setAdapter(childrenAdapter);
        }
    }

    private void requestPermissions() {
        String[] permissions = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.SEND_SMS,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        };

        boolean allPermissionsGranted = true;
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                allPermissionsGranted = false;
                break;
            }
        }

        if (!allPermissionsGranted) {
            ActivityCompat.requestPermissions(this, permissions, PERMISSION_REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (!allGranted) {
                Toast.makeText(this, "Location permission required to view children's locations", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onMapReady(GoogleMap map) {
        try {
            googleMap = map;
            
            // Enable location button
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                googleMap.setMyLocationEnabled(true);
            }
            
            // Load and display geofences
            loadGeofences();
            
            // Note: Map will be centered when child locations load
            // Don't set default location - wait for real child location data

            // Allow parent to add geofences by long-pressing the map
            googleMap.setOnMapLongClickListener(latLng -> {
                showCreateGeofenceDialog(latLng);
            });
            
        } catch (Exception e) {
            // Handle Maps API errors gracefully
            android.widget.TextView mapErrorText = findViewById(R.id.mapErrorText);
            if (mapErrorText != null) {
                mapErrorText.setText("⚠️ Maps not available. Please check Google Maps API key configuration.");
                mapErrorText.setVisibility(android.view.View.VISIBLE);
            }
            if (mapView != null) {
                mapView.setVisibility(android.view.View.GONE);
            }
            android.util.Log.e("ParentDashboard", "Maps ready failed: " + e.getMessage());
        }
    }
    
    private void showCreateGeofenceDialog(LatLng latLng) {
        android.widget.EditText radiusInput = new android.widget.EditText(this);
        radiusInput.setHint("Radius (meters)");
        radiusInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        android.widget.EditText nameInput = new android.widget.EditText(this);
        nameInput.setHint("Zone name (e.g., Home)");
        android.widget.Spinner typeSpinner = new android.widget.Spinner(this);
        java.util.ArrayList<String> types = new java.util.ArrayList<>();
        types.add("safe");
        types.add("danger");
        typeSpinner.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, 0);
        layout.addView(nameInput);
        layout.addView(radiusInput);
        layout.addView(typeSpinner);

        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Create Geofence")
            .setMessage("Long-pressed: " + latLng.latitude + ", " + latLng.longitude)
            .setView(layout)
            .setPositiveButton("Add", (d, w) -> {
                String name = nameInput.getText().toString().trim();
                String radiusStr = radiusInput.getText().toString().trim();
                String type = (String) typeSpinner.getSelectedItem();
                if (name.isEmpty() || radiusStr.isEmpty()) {
                    Toast.makeText(this, "Enter name and radius", Toast.LENGTH_SHORT).show();
                    return;
                }
                float radius = Float.parseFloat(radiusStr);
                addGeofenceViaService(latLng.latitude, latLng.longitude, radius, name, type);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void addGeofenceViaService(double lat, double lng, float radius, String zoneName, String zoneType) {
        if (userId == null) {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show();
            return;
        }
        
        // Store geofence in Firebase under users/{parentId}/geofences
        String zoneId = userId + "_" + System.currentTimeMillis();
        java.util.Map<String, Object> geofenceData = new java.util.HashMap<>();
        geofenceData.put("latitude", lat);
        geofenceData.put("longitude", lng);
        geofenceData.put("radius", radius);
        geofenceData.put("zoneName", zoneName);
        geofenceData.put("zoneType", zoneType);
        geofenceData.put("createdAt", System.currentTimeMillis());
        geofenceData.put("userId", userId);
        
        databaseReference.child("users").child(userId).child("geofences").child(zoneId)
            .setValue(geofenceData)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Geofence added: " + zoneName, Toast.LENGTH_SHORT).show();
                // Reload geofences to display on map
                loadGeofences();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Failed to add geofence: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
        
        // Also notify child devices via GeofencingService if needed
        Intent intent = new Intent(this, GeofencingService.class);
        intent.setAction("ADD_GEOFENCE");
        intent.putExtra("latitude", lat);
        intent.putExtra("longitude", lng);
        intent.putExtra("radius", radius);
        intent.putExtra("zoneName", zoneName);
        intent.putExtra("zoneType", zoneType);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private void loadChildrenData() {
        if (userId == null) {
            android.util.Log.e("ParentDashboard", "User ID is null, cannot load children");
            return;
        }
        
        android.util.Log.d("ParentDashboard", "Loading children for user: " + userId);
        
        databaseReference.child("users").child(userId).child("children")
            .addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    android.util.Log.d("ParentDashboard", "Children data changed, snapshot exists: " + dataSnapshot.exists());
                    childrenList.clear();

                    if (!dataSnapshot.exists()) {
                        android.util.Log.d("ParentDashboard", "No children found for this parent");
                        childrenAdapter.notifyDataSetChanged();
                        updateChildrenCount();
                        updateConnectionStatus();
                        return;
                    }

                    for (DataSnapshot childSnapshot : dataSnapshot.getChildren()) {
                        String childId = childSnapshot.getKey();
                        if (childId == null) continue;
                        fetchChildDetails(childId);
                        loadLatestLocationForChild(childId);
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    Toast.makeText(ParentDashboardActivity.this, "Failed to load children data", Toast.LENGTH_SHORT).show();
                }
            });
    }

    private java.util.Map<String, ValueEventListener> locationListeners = new java.util.HashMap<>();
    
    private void loadChildrenLocations() {
        if (userId == null || googleMap == null) return;
        
        // Remove old listeners
        for (java.util.Map.Entry<String, ValueEventListener> entry : locationListeners.entrySet()) {
            databaseReference.child("users").child(entry.getKey()).child("location")
                .removeEventListener(entry.getValue());
        }
        locationListeners.clear();
        
        // Listen to both live_locations and users/{childId}/location paths for each child
        for (ChildInfo child : childrenList) {
            String childId = child.getId();
            setupLocationListenerForChild(childId);
        }
    }
    
    private void setupLocationListenerForChild(String childId) {
        if (locationListeners.containsKey(childId)) {
            return; // Already listening
        }
        
        // Listen to users/{childId}/location (primary path)
        ValueEventListener locationListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isChildOfParent(childId)) return;
                Double lat = snapshot.child("lat").getValue(Double.class);
                Double lng = snapshot.child("lng").getValue(Double.class);
                Long timestamp = snapshot.child("timestamp").getValue(Long.class);
                
                if (lat != null && lng != null) {
                    android.util.Log.d("ParentDashboard", "Location from users/{childId}/location: " + lat + ", " + lng);
                    updateChildMarker(childId, lat, lng, timestamp);
                }
            }
            
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("ParentDashboard", "Error loading location from users/{childId}/location: " + error.getMessage());
            }
        };
        
        databaseReference.child("users").child(childId).child("location")
            .addValueEventListener(locationListener);
        locationListeners.put(childId, locationListener);
        
        // Also listen to live_locations/{childId}/latest (backup path)
        databaseReference.child("live_locations").child(childId).child("latest")
            .addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (!isChildOfParent(childId)) return;
                    Double lat = snapshot.child("latitude").getValue(Double.class);
                    Double lng = snapshot.child("longitude").getValue(Double.class);
                    Long timestamp = snapshot.child("timestamp").getValue(Long.class);
                    
                    if (lat != null && lng != null) {
                        android.util.Log.d("ParentDashboard", "Location from live_locations: " + lat + ", " + lng);
                        updateChildMarker(childId, lat, lng, timestamp);
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    android.util.Log.e("ParentDashboard", "Error loading location from live_locations: " + error.getMessage());
                }
            });
    }

    private boolean isChildOfParent(String childId) {
        // Check if the child is linked to this parent
        for (ChildInfo child : childrenList) {
            if (child.getId().equals(childId)) {
                return true;
            }
        }
        return false;
    }

    private String getChildName(String childId) {
        for (ChildInfo child : childrenList) {
            if (child.getId().equals(childId)) {
                return child.getName();
            }
        }
        return null;
    }

    private String formatTimestamp(Long timestamp) {
        if (timestamp == null) return "Unknown";
        
        long currentTime = System.currentTimeMillis();
        long diff = currentTime - timestamp;
        
        if (diff < 60000) { // Less than 1 minute
            return "Just now";
        } else if (diff < 3600000) { // Less than 1 hour
            return (diff / 60000) + " minutes ago";
        } else if (diff < 86400000) { // Less than 1 day
            return (diff / 3600000) + " hours ago";
        } else {
            return (diff / 86400000) + " days ago";
        }
    }

    private void refreshChildrenLocations() {
        loadChildrenLocations();
        Toast.makeText(this, "Refreshing children locations...", Toast.LENGTH_SHORT).show();
    }

    private void centerMapOnChildren() {
        if (childMarkers.isEmpty()) {
            Toast.makeText(this, "No children locations available", Toast.LENGTH_SHORT).show();
            return;
        }
        
        // Calculate bounds to fit all children markers
        com.google.android.gms.maps.model.LatLngBounds.Builder builder = new com.google.android.gms.maps.model.LatLngBounds.Builder();
        for (Marker marker : childMarkers.values()) {
            builder.include(marker.getPosition());
        }
        
        try {
            googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 100));
        } catch (Exception e) {
            // If only one marker, just center on it
            if (childMarkers.size() == 1) {
                Marker marker = childMarkers.values().iterator().next();
                googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(marker.getPosition(), 15));
            }
        }
    }

    private void showAddChildDialog() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("➕ Add Child")
            .setMessage("Choose how to add your child:")
            .setPositiveButton("Generate Invite Code", (dialog, which) -> {
                generateInviteCode();
            })
            .setNeutralButton("Enter Child Invite Code", (dialog, which) -> {
                showChildCodeInputDialog();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
    
    private void showEmailInputDialog() {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Child's email address");
        input.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        new android.app.AlertDialog.Builder(this)
            .setTitle("Enter Child's Email")
            .setMessage("Enter your child's email address:")
            .setView(input)
            .setPositiveButton("Send Invite", (dialog, which) -> {
                String email = input.getText().toString().trim();
                if (!email.isEmpty()) {
                    sendInviteToChild(email);
                } else {
                    Toast.makeText(this, "Please enter child's email", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showChildCodeInputDialog() {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Enter child's invite code");
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        new android.app.AlertDialog.Builder(this)
            .setTitle("Link by Invite Code")
            .setMessage("Enter the code from your child's app Profile:")
            .setView(input)
            .setPositiveButton("Link", (dialog, which) -> {
                String code = input.getText().toString().trim();
                if (!code.isEmpty()) {
                    ParentChildLinkingFirestore linking = new ParentChildLinkingFirestore(this);
                    linking.linkParentToChildByChildInviteCode(userId, code, new ParentChildLinkingFirestore.LinkingCallback() {
                        @Override
                        public void onSuccess(String message) {
                            runOnUiThread(() -> Toast.makeText(ParentDashboardActivity.this, message, Toast.LENGTH_LONG).show());
                            loadChildrenData();
                        }
                        @Override
                        public void onError(String error) {
                            runOnUiThread(() -> Toast.makeText(ParentDashboardActivity.this, error, Toast.LENGTH_LONG).show());
                        }
                    });
                } else {
                    Toast.makeText(this, "Please enter the code", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
    
    private void generateInviteCode() {
        ParentChildLinkingFirestore linking = new ParentChildLinkingFirestore(this);
        linking.generateParentInviteCode(new ParentChildLinkingFirestore.LinkingCallback() {
            @Override
            public void onSuccess(String message) {
                runOnUiThread(() -> {
                    // Show the invite code in a dialog
                    android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(ParentDashboardActivity.this);
                    builder.setTitle("🔑 Your Invite Code");
                    builder.setMessage(message + "\n\nShare this code with your child to connect them to your account.\n\nYour child should:\n1. Open their SilentGuardian app\n2. Tap 'Connect to Parent'\n3. Enter this code or your email");
                    builder.setPositiveButton("Copy Code", (dialog, which) -> {
                        // Copy to clipboard
                        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                        String code = message.replace("Your invite code: ", "");
                        android.content.ClipData clip = android.content.ClipData.newPlainText("Invite Code", code);
                        clipboard.setPrimaryClip(clip);
                        Toast.makeText(ParentDashboardActivity.this, "Code copied to clipboard!", Toast.LENGTH_SHORT).show();
                    });
                    builder.setNegativeButton("Close", null);
                    builder.show();
                });
            }
            
            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    Toast.makeText(ParentDashboardActivity.this, "Error: " + error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }
    
    private void sendInviteToChild(String childEmail) {
        // TODO: Implement email invitation system
        Toast.makeText(this, "Email invitation feature coming soon! Use invite code for now.", Toast.LENGTH_LONG).show();
    }

    private void showMapError(String message) {
        android.widget.TextView mapErrorText = findViewById(R.id.mapErrorText);
        if (mapErrorText != null) {
            mapErrorText.setText("⚠️ " + message);
            mapErrorText.setVisibility(android.view.View.VISIBLE);
        }
        if (mapView != null) {
            mapView.setVisibility(android.view.View.GONE);
        }
        android.util.Log.e("ParentDashboard", "Map error: " + message);
    }

    private void startLiveLocationUpdates() {
        if (googleMap == null) return;
        
        // This method is now handled by loadChildrenLocations() which sets up listeners
        // for each child individually. This method can be kept for backward compatibility
        // but the main location loading is done in loadChildrenLocations()
        android.util.Log.d("ParentDashboard", "Live location updates started");
    }

    private void updateChildMarker(String childId, double latitude, double longitude, Long timestamp) {
        if (googleMap == null) return;
        
        // Remove existing marker for this child
        if (childMarkers.containsKey(childId)) {
            childMarkers.get(childId).remove();
        }
        
        // Create new marker
        LatLng location = new LatLng(latitude, longitude);
        String childName = getChildName(childId);
        String title = childName != null ? childName : "Child Location";
        MarkerOptions markerOptions = new MarkerOptions()
            .position(location)
            .title(title)
            .snippet("Last updated: " + (timestamp != null ? new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date(timestamp)) : "Unknown"));
        
        // Add marker to map
        Marker marker = googleMap.addMarker(markerOptions);
        childMarkers.put(childId, marker);
        
        // Move camera to show child location (always center on latest update)
        googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(location, 16));
        
        android.util.Log.d("ParentDashboard", "Updated marker for child " + childId + " at " + latitude + ", " + longitude);
    }
    
    private java.util.Map<String, com.google.android.gms.maps.model.Circle> geofenceCircles = new java.util.HashMap<>();
    
    private void loadGeofences() {
        if (userId == null || googleMap == null) return;
        
        android.util.Log.d("ParentDashboard", "Loading geofences for parent: " + userId);
        
        // Load geofences from users/{parentId}/geofences
        databaseReference.child("users").child(userId).child("geofences")
            .addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    // Clear existing geofence circles
                    for (com.google.android.gms.maps.model.Circle circle : geofenceCircles.values()) {
                        circle.remove();
                    }
                    geofenceCircles.clear();
                    
                    if (!snapshot.exists()) {
                        android.util.Log.d("ParentDashboard", "No geofences found for parent");
                        return;
                    }
                    
                    for (DataSnapshot geofenceSnapshot : snapshot.getChildren()) {
                        try {
                            Double latitude = geofenceSnapshot.child("latitude").getValue(Double.class);
                            Double longitude = geofenceSnapshot.child("longitude").getValue(Double.class);
                            Double radius = geofenceSnapshot.child("radius").getValue(Double.class);
                            String zoneName = geofenceSnapshot.child("zoneName").getValue(String.class);
                            String zoneType = geofenceSnapshot.child("zoneType").getValue(String.class);
                            String zoneId = geofenceSnapshot.getKey();
                            
                            if (latitude != null && longitude != null && radius != null && zoneName != null) {
                                // Create circle on map
                                com.google.android.gms.maps.model.CircleOptions circleOptions = 
                                    new com.google.android.gms.maps.model.CircleOptions()
                                        .center(new LatLng(latitude, longitude))
                                        .radius(radius)
                                        .strokeWidth(3f);
                                
                                // Color based on zone type
                                if ("danger".equals(zoneType)) {
                                    circleOptions.strokeColor(0xFFFF0000); // Red
                                    circleOptions.fillColor(0x22FF0000); // Semi-transparent red
                                } else {
                                    circleOptions.strokeColor(0xFF00FF00); // Green
                                    circleOptions.fillColor(0x2200FF00); // Semi-transparent green
                                }
                                
                                com.google.android.gms.maps.model.Circle circle = googleMap.addCircle(circleOptions);
                                geofenceCircles.put(zoneId, circle);
                                
                                android.util.Log.d("ParentDashboard", "Geofence displayed: " + zoneName + " at " + latitude + ", " + longitude);
                            }
                        } catch (Exception e) {
                            android.util.Log.e("ParentDashboard", "Error displaying geofence: " + e.getMessage());
                        }
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    android.util.Log.e("ParentDashboard", "Error loading geofences: " + error.getMessage());
                }
            });
    }
    
    private void addChild(String emailOrCode) {
        // For parents, we'll implement a different approach
        // Parents can generate invite codes for children to use
        ParentChildLinking linking = new ParentChildLinking(this);
        
        if (emailOrCode.contains("@")) {
            // It's an email - we need to find the child and create the relationship
            Toast.makeText(this, "Please ask your child to connect using your invite code", Toast.LENGTH_LONG).show();
        } else {
            // It's an invite code - this shouldn't happen for parents
            Toast.makeText(this, "Parents should generate invite codes for children to use", Toast.LENGTH_LONG).show();
        }
    }

    private void showDailySummary() {
        Intent intent = new Intent(this, DailySummaryActivity.class);
        startActivity(intent);
    }

    private void onChildSelected(ChildInfo child) {
        // Center map on selected child
        Marker marker = childMarkers.get(child.getId());
        if (marker != null) {
            googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(marker.getPosition(), 15));
        }
    }

    private void updateChildrenCount() {
        childrenCountText.setText("Children: " + childrenList.size());
    }

    private void updateConnectionStatus() {
        if (connectionStatusText == null || connectionDetailText == null) return;
        if (childrenList.isEmpty()) {
            connectionStatusText.setText("No children connected");
            connectionDetailText.setText("Generate an invite code or enter your child's code to link.");
        } else {
            int count = childrenList.size();
            connectionStatusText.setText("Connected to " + count + (count == 1 ? " child" : " children"));
            StringBuilder detail = new StringBuilder();
            detail.append("Linked children: ");
            for (int i = 0; i < childrenList.size(); i++) {
                detail.append(childrenList.get(i).getName());
                if (i < childrenList.size() - 1) detail.append(", ");
            }
            connectionDetailText.setText(detail.toString());
        }
    }

    // settings moved into profile

    private void openProfile() {
        Intent intent = new Intent(this, ProfileActivity.class);
        startActivity(intent);
    }
    
    private void openGeofencingActivity() {
        Intent intent = new Intent(this, GeofencingActivity.class);
        startActivity(intent);
    }

    private void logout() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Yes", (dialog, which) -> {
                mAuth.signOut();
                Intent intent = new Intent(this, LoginActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            })
            .setNegativeButton("No", null)
            .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        
        // Remove video alert listeners
        for (java.util.Map.Entry<String, ValueEventListener> entry : videoAlertListeners.entrySet()) {
            String childId = entry.getKey();
            ValueEventListener listener = entry.getValue();
            if (userId != null && childId != null) {
                databaseReference.child("alerts").child(userId).child(childId).child("latestVideo")
                    .removeEventListener(listener);
            }
        }
        videoAlertListeners.clear();
        
        mapView.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        mapView.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        mapView.onLowMemory();
    }

    // ChildInfo class
    public static class ChildInfo {
        private String id;
        private String name;
        private String email;
        private boolean isActive;

        public ChildInfo(String id, String name, String email, boolean isActive) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.isActive = isActive;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public String getEmail() { return email; }
        public boolean isActive() { return isActive; }
    }

    // ChildrenAdapter class
    public static class ChildrenAdapter extends RecyclerView.Adapter<ChildrenAdapter.ChildViewHolder> {
        private List<ChildInfo> children;
        private OnChildClickListener listener;

        public interface OnChildClickListener {
            void onChildClick(ChildInfo child);
        }

        public ChildrenAdapter(List<ChildInfo> children, OnChildClickListener listener) {
            this.children = children;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ChildViewHolder onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
            android.view.View view = android.view.LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ChildViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ChildViewHolder holder, int position) {
            ChildInfo child = children.get(position);
            holder.nameText.setText(child.getName());
            holder.statusText.setText(child.isActive() ? "🟢 Active" : "🔴 Offline");
            
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onChildClick(child);
                }
            });
        }

        @Override
        public int getItemCount() {
            return children.size();
        }

        public static class ChildViewHolder extends RecyclerView.ViewHolder {
            TextView nameText, statusText;

            public ChildViewHolder(@NonNull android.view.View itemView) {
                super(itemView);
                nameText = itemView.findViewById(android.R.id.text1);
                statusText = itemView.findViewById(android.R.id.text2);
            }
        }
    }

    // Emergency and recording methods
    private void handleEmergency() {
        // Send emergency alert to all children
        if (userId != null) {
            databaseReference.child("emergency_alerts").child(userId).setValue(true)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "🚨 Emergency alert sent to all children!", Toast.LENGTH_LONG).show();
                    // Also send SMS to emergency contacts
                    sendEmergencySMS();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to send emergency alert", Toast.LENGTH_SHORT).show();
                });
        }
    }

    private void sendSOSAlert() {
        // Send SOS alert to specific child or all children
        if (childrenList.isEmpty()) {
            Toast.makeText(this, "No children connected", Toast.LENGTH_SHORT).show();
            return;
        }
        
        // For now, send to all children
        for (ChildInfo child : childrenList) {
            databaseReference.child("sos_alerts").child(child.getId()).setValue(true);
        }
        Toast.makeText(this, "🆘 SOS alert sent to children", Toast.LENGTH_LONG).show();
    }

    private void sendEmergencySMS() {
        // Send SMS to emergency contacts
        String emergencyMessage = "🚨 EMERGENCY ALERT from SilentGuardian Parent Dashboard! Please check immediately.";
        
        // For demo purposes, you can add emergency contact numbers here
        String[] emergencyNumbers = {"+1234567890"}; // Replace with actual emergency numbers
        
        for (String number : emergencyNumbers) {
            try {
                SmsManager smsManager = SmsManager.getDefault();
                smsManager.sendTextMessage(number, null, emergencyMessage, null, null);
            } catch (Exception e) {
                android.util.Log.e("EmergencySMS", "Failed to send SMS: " + e.getMessage());
            }
        }
    }

    private java.util.Map<String, com.google.firebase.database.ChildEventListener> evidenceListeners = new java.util.HashMap<>();

    private void fetchChildDetails(String childId) {
        databaseReference.child("users").child(childId)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                    String childEmail = snapshot.child("email").getValue(String.class);
                    String childName = snapshot.child("name").getValue(String.class);
                    if (childName == null && childEmail != null && childEmail.contains("@")) {
                        childName = childEmail.split("@")[0];
                    }
                    if (childName == null) {
                        childName = "Child";
                    }
                    Boolean isActive = snapshot.child("is_active").getValue(Boolean.class);
                    upsertChildInfo(childId, childName, childEmail != null ? childEmail : "", isActive != null ? isActive : false);
                    startListeningToChildEvidence(childId);
                }

                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    android.util.Log.e("ParentDashboard", "Failed to fetch child details: " + error.getMessage());
                }
            });
    }

    private void loadLatestLocationForChild(String childId) {
        databaseReference.child("live_locations").child(childId).child("latest")
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                    if (!isChildOfParent(childId)) return;
                    Double latitude = snapshot.child("latitude").getValue(Double.class);
                    Double longitude = snapshot.child("longitude").getValue(Double.class);
                    Long timestamp = snapshot.child("timestamp").getValue(Long.class);
                    if (latitude != null && longitude != null) {
                        updateChildMarker(childId, latitude, longitude, timestamp);
                    }
                }

                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) { }
            });
    }

    private void upsertChildInfo(String childId, String childName, String childEmail, boolean isActive) {
        boolean updated = false;
        for (int i = 0; i < childrenList.size(); i++) {
            ChildInfo info = childrenList.get(i);
            if (info.getId().equals(childId)) {
                childrenList.set(i, new ChildInfo(childId, childName, childEmail, isActive));
                updated = true;
                break;
            }
        }
        if (!updated) {
            childrenList.add(new ChildInfo(childId, childName, childEmail, isActive));
            // Set up location listener for new child
            if (googleMap != null) {
                setupLocationListenerForChild(childId);
            }
            // Set up video alert listener for new child
            setupVideoAlertListenerForChild(childId);
        }
        childrenAdapter.notifyDataSetChanged();
        updateChildrenCount();
        updateConnectionStatus();
    }

    private void startEvidenceListener() {
        if (userId == null) {
            android.util.Log.e("ParentDashboard", "User ID is null, cannot listen for evidence");
            return;
        }
        
        // Listen to children node and add listeners dynamically when children are added
        databaseReference.child("users").child(userId).child("children")
            .addChildEventListener(new com.google.firebase.database.ChildEventListener() {
                @Override
                public void onChildAdded(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                    String childId = snapshot.getKey();
                    if (childId != null && !evidenceListeners.containsKey(childId)) {
                        startListeningToChildEvidence(childId);
                    }
                }
                
                @Override
                public void onChildChanged(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                    // Handle updates if needed
                }
                
                @Override
                public void onChildRemoved(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                    String childId = snapshot.getKey();
                    if (childId != null && evidenceListeners.containsKey(childId)) {
                        databaseReference.child("users").child(childId).child("evidence")
                            .removeEventListener(evidenceListeners.get(childId));
                        evidenceListeners.remove(childId);
                    }
                }
                
                @Override
                public void onChildMoved(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                    // Handle move if needed
                }
                
                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    android.util.Log.e("ParentDashboard", "Children listener cancelled: " + error.getMessage());
                }
            });
    }

    private void startListeningToChildEvidence(String childId) {
        if (evidenceListeners.containsKey(childId)) {
            return; // Already listening
        }
        
        com.google.firebase.database.ChildEventListener listener = new com.google.firebase.database.ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                String videoId = snapshot.getKey();
                String videoUrl = snapshot.child("url").getValue(String.class);
                Long timestamp = snapshot.child("timestamp").getValue(Long.class);
                
                if (videoUrl != null && videoId != null) {
                    // Get child name from children list
                    final String[] childName = {"Child"};
                    for (ChildInfo child : childrenList) {
                        if (child.getId().equals(childId)) {
                            childName[0] = child.getName();
                            break;
                        }
                    }
                    
                    // If not found in list, get from database
                    if ("Child".equals(childName[0])) {
                        databaseReference.child("users").child(childId)
                            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                                    String name = snapshot.child("name").getValue(String.class);
                                    String email = snapshot.child("email").getValue(String.class);
                                    if (name == null && email != null && email.contains("@")) {
                                        name = email.split("@")[0];
                                    }
                                    if (name == null) {
                                        name = "Child";
                                    }
                                    EvidenceNotificationHelper.showEvidenceNotification(
                                        ParentDashboardActivity.this,
                                        name,
                                        videoUrl,
                                        videoId
                                    );
                                }

                                @Override
                                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                                    EvidenceNotificationHelper.showEvidenceNotification(
                                        ParentDashboardActivity.this,
                                        childName[0],
                                        videoUrl,
                                        videoId
                                    );
                                }
                            });
                    } else {
                        // Show notification to parent
                        EvidenceNotificationHelper.showEvidenceNotification(
                            ParentDashboardActivity.this,
                            childName[0],
                            videoUrl,
                            videoId
                        );
                    }
                }
            }
            
            @Override
            public void onChildChanged(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                // Handle updates if needed
            }
            
            @Override
            public void onChildRemoved(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                // Handle removal if needed
            }
            
            @Override
            public void onChildMoved(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                // Handle move if needed
            }
            
            @Override
            public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                android.util.Log.e("ParentDashboard", "Evidence listener cancelled for child " + childId + ": " + error.getMessage());
            }
        };
        
        databaseReference.child("users").child(childId).child("evidence")
            .addChildEventListener(listener);
        evidenceListeners.put(childId, listener);
    }
    
    private ValueEventListener videoAlertListener;
    
    private void startVideoAlertListener() {
        if (userId == null) {
            android.util.Log.e("ParentDashboard", "User ID is null, cannot listen for video alerts");
            return;
        }
        
        android.util.Log.d("ParentDashboard", "Starting video alert listener for parent: " + userId);
        
        // Listen to alerts/{parentUID}/{childUID}/latestVideo for all children
        // We'll set up listeners for each child as they're added
        // For now, listen to the alerts/{parentUID} node and check for latestVideo changes
        databaseReference.child("alerts").child(userId)
            .addChildEventListener(new com.google.firebase.database.ChildEventListener() {
                @Override
                public void onChildAdded(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                    String childId = snapshot.getKey();
                    if (childId != null) {
                        setupVideoAlertListenerForChild(childId);
                    }
                }
                
                @Override
                public void onChildChanged(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                    String childId = snapshot.getKey();
                    if (childId != null) {
                        checkForNewVideo(snapshot, childId);
                    }
                }
                
                @Override
                public void onChildRemoved(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                    // Handle removal if needed
                }
                
                @Override
                public void onChildMoved(@NonNull com.google.firebase.database.DataSnapshot snapshot, String previousChildName) {
                    // Handle move if needed
                }
                
                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    android.util.Log.e("ParentDashboard", "Video alert listener cancelled: " + error.getMessage());
                }
            });
        
        // Also set up listeners for existing children
        for (ChildInfo child : childrenList) {
            setupVideoAlertListenerForChild(child.getId());
        }
    }
    
    private java.util.Map<String, ValueEventListener> videoAlertListeners = new java.util.HashMap<>();
    
    private void setupVideoAlertListenerForChild(String childId) {
        if (userId == null || childId == null || videoAlertListeners.containsKey(childId)) {
            return;
        }
        
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String videoUrl = snapshot.getValue(String.class);
                if (videoUrl != null && !videoUrl.isEmpty()) {
                    android.util.Log.d("ParentDashboard", "New video alert received for child " + childId);
                    showVideoNotification(childId, videoUrl);
                }
            }
            
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("ParentDashboard", "Video alert listener error: " + error.getMessage());
            }
        };
        
        databaseReference.child("alerts").child(userId).child(childId).child("latestVideo")
            .addValueEventListener(listener);
        videoAlertListeners.put(childId, listener);
    }
    
    private void checkForNewVideo(com.google.firebase.database.DataSnapshot snapshot, String childId) {
        com.google.firebase.database.DataSnapshot latestVideoSnapshot = snapshot.child("latestVideo");
        if (latestVideoSnapshot.exists()) {
            String videoUrl = latestVideoSnapshot.getValue(String.class);
            if (videoUrl != null && !videoUrl.isEmpty()) {
                android.util.Log.d("ParentDashboard", "New video detected for child " + childId);
                showVideoNotification(childId, videoUrl);
            }
        }
    }
    
    private void showVideoNotification(String childId, String videoUrl) {
        // Get child name
        String childName = getChildName(childId);
        if (childName == null) {
            childName = "Your child";
        }
        
        // Create notification
        android.app.NotificationManager notificationManager = 
            (android.app.NotificationManager) getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        
        if (notificationManager == null) return;
        
        // Create intent to open VideoViewerActivity
        Intent intent = new Intent(this, VideoViewerActivity.class);
        intent.putExtra("videoUrl", videoUrl);
        intent.putExtra("childId", childId);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        
        android.app.PendingIntent pendingIntent = android.app.PendingIntent.getActivity(
            this,
            (int) System.currentTimeMillis(),
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE
        );
        
        android.app.Notification notification = new androidx.core.app.NotificationCompat.Builder(this, NotificationUtils.getVideoAlertsChannelId())
            .setContentTitle("New Emergency Video Evidence")
            .setContentText("A new video was recorded by " + childName + ". Tap to view.")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setDefaults(android.app.Notification.DEFAULT_ALL)
            .build();
        
        int notificationId = (int) System.currentTimeMillis();
        notificationManager.notify(notificationId, notification);
        
        android.util.Log.d("ParentDashboard", "Video notification shown for child " + childId);
    }

}
