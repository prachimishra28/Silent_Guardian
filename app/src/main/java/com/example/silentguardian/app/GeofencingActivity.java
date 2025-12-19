package com.example.silentguardian.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

public class GeofencingActivity extends AppCompatActivity implements OnMapReadyCallback {

    private GoogleMap googleMap;
    private FusedLocationProviderClient fusedLocationClient;
    private DatabaseReference databaseReference;
    private String userId;
    
    private EditText zoneNameEditText;
    private EditText radiusEditText;
    private RadioGroup zoneTypeRadioGroup;
    private Button saveGeofenceButton;
    private TextView currentLocationText;
    
    private Marker geofenceMarker;
    private Circle geofenceCircle;
    private LatLng selectedLocation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_geofencing);

        // Initialize Firebase
        FirebaseAuth mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            userId = currentUser.getUid();
        } else {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Initialize location client
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Initialize views
        zoneNameEditText = findViewById(R.id.zoneNameEditText);
        radiusEditText = findViewById(R.id.radiusEditText);
        zoneTypeRadioGroup = findViewById(R.id.zoneTypeRadioGroup);
        saveGeofenceButton = findViewById(R.id.saveGeofenceButton);
        currentLocationText = findViewById(R.id.currentLocationText);

        // Initialize map
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.mapFragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        // Request permissions
        requestPermissions();

        // Set up click listeners
        saveGeofenceButton.setOnClickListener(v -> saveGeofence());
        
        // Update preview when radius changes
        radiusEditText.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateGeofencePreview();
            }
            
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
        
        // Update preview when zone type changes
        zoneTypeRadioGroup.setOnCheckedChangeListener((group, checkedId) -> updateGeofencePreview());
        
        // Get current location
        getCurrentLocation();
    }

    private void requestPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    100);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            getCurrentLocation();
        }
    }

    private void getCurrentLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation()
                    .addOnSuccessListener(this, new OnSuccessListener<Location>() {
                        @Override
                        public void onSuccess(Location location) {
                            if (location != null && googleMap != null) {
                                LatLng currentLatLng = new LatLng(location.getLatitude(), location.getLongitude());
                                googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(currentLatLng, 15));
                                selectedLocation = currentLatLng;
                                updateGeofencePreview();
                                currentLocationText.setText("Current: " + location.getLatitude() + ", " + location.getLongitude());
                            }
                        }
                    });
        }
    }

    @Override
    public void onMapReady(GoogleMap map) {
        googleMap = map;
        
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            googleMap.setMyLocationEnabled(true);
        }
        
        // Allow user to tap on map to set geofence location
        googleMap.setOnMapClickListener(latLng -> {
            selectedLocation = latLng;
            updateGeofencePreview();
            currentLocationText.setText("Selected: " + latLng.latitude + ", " + latLng.longitude);
        });
        
        getCurrentLocation();
    }

    private void updateGeofencePreview() {
        if (selectedLocation == null || googleMap == null) return;
        
        // Remove existing marker and circle
        if (geofenceMarker != null) {
            geofenceMarker.remove();
        }
        if (geofenceCircle != null) {
            geofenceCircle.remove();
        }
        
        // Add marker at selected location
        geofenceMarker = googleMap.addMarker(new MarkerOptions()
                .position(selectedLocation)
                .title("Geofence Center"));
        
        // Add circle preview if radius is set
        String radiusText = radiusEditText.getText().toString();
        if (!radiusText.isEmpty()) {
            try {
                float radius = Float.parseFloat(radiusText);
                CircleOptions circleOptions = new CircleOptions()
                        .center(selectedLocation)
                        .radius(radius)
                        .strokeWidth(3f);
                
                // Color based on zone type
                RadioButton selectedRadio = findViewById(zoneTypeRadioGroup.getCheckedRadioButtonId());
                if (selectedRadio != null && selectedRadio.getText().toString().contains("Danger")) {
                    circleOptions.strokeColor(0xFFFF0000); // Red
                    circleOptions.fillColor(0x22FF0000);
                } else {
                    circleOptions.strokeColor(0xFF00FF00); // Green
                    circleOptions.fillColor(0x2200FF00);
                }
                
                geofenceCircle = googleMap.addCircle(circleOptions);
            } catch (NumberFormatException e) {
                // Invalid radius, ignore
            }
        }
    }

    private void saveGeofence() {
        if (selectedLocation == null) {
            Toast.makeText(this, "Please select a location on the map", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String zoneName = zoneNameEditText.getText().toString().trim();
        if (zoneName.isEmpty()) {
            Toast.makeText(this, "Please enter a zone name", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String radiusText = radiusEditText.getText().toString().trim();
        if (radiusText.isEmpty()) {
            Toast.makeText(this, "Please enter a radius", Toast.LENGTH_SHORT).show();
            return;
        }
        
        float radius;
        try {
            radius = Float.parseFloat(radiusText);
            if (radius <= 0) {
                Toast.makeText(this, "Radius must be greater than 0", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Invalid radius value", Toast.LENGTH_SHORT).show();
            return;
        }
        
        RadioButton selectedRadio = findViewById(zoneTypeRadioGroup.getCheckedRadioButtonId());
        String zoneType = "safe";
        if (selectedRadio != null && selectedRadio.getText().toString().contains("Danger")) {
            zoneType = "danger";
        }
        
        // Save to Firebase
        String geofenceId = userId + "_" + System.currentTimeMillis();
        Map<String, Object> geofenceData = new HashMap<>();
        geofenceData.put("latitude", selectedLocation.latitude);
        geofenceData.put("longitude", selectedLocation.longitude);
        geofenceData.put("radius", radius);
        geofenceData.put("zoneName", zoneName);
        geofenceData.put("zoneType", zoneType);
        geofenceData.put("createdAt", System.currentTimeMillis());
        geofenceData.put("userId", userId);
        
        databaseReference.child("users").child(userId).child("geofences").child(geofenceId)
                .setValue(geofenceData)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Geofence saved successfully!", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to save geofence: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }
}

