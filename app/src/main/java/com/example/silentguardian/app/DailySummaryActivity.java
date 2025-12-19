package com.example.silentguardian.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DailySummaryActivity extends AppCompatActivity {

    private TextView dateText, distanceText, lastSeenText;
    private Spinner childSpinner;
    private RecyclerView timelineRecyclerView;
    private Button refreshButton, shareButton;
    
    private FirebaseAuth mAuth;
    private DatabaseReference databaseReference;
    private String userId;
    
    private List<ParentDashboardActivity.ChildInfo> childrenList = new ArrayList<>();
    private List<TimelineItem> timelineItems = new ArrayList<>();
    private TimelineAdapter timelineAdapter;
    private ArrayAdapter<String> childAdapter;
    private boolean hasLoadedInitialSummary = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_daily_summary);

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            userId = currentUser.getUid();
        }

        // Initialize views
        initializeViews();
        
        // Set up click listeners
        setupClickListeners();
        
        // Set up RecyclerView
        setupRecyclerView();
        
        // Set up spinner
        setupSpinner();
        
        // Load data
        loadChildrenData();
        updateDateText();
    }

    private void initializeViews() {
        dateText = findViewById(R.id.dateText);
        distanceText = findViewById(R.id.distanceText);
        lastSeenText = findViewById(R.id.lastSeenText);
        childSpinner = findViewById(R.id.childSpinner);
        timelineRecyclerView = findViewById(R.id.timelineRecyclerView);
        refreshButton = findViewById(R.id.refreshButton);
        shareButton = findViewById(R.id.shareButton);
    }

    private void setupClickListeners() {
        refreshButton.setOnClickListener(v -> refreshData());
        shareButton.setOnClickListener(v -> shareSummary());
    }

    private void setupRecyclerView() {
        timelineAdapter = new TimelineAdapter(timelineItems);
        timelineRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        timelineRecyclerView.setAdapter(timelineAdapter);
    }

    private void setupSpinner() {
        childAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new ArrayList<String>());
        childAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        childSpinner.setAdapter(childAdapter);
        childSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                if (position >= 0 && position < childrenList.size()) {
                    loadChildSummary(childrenList.get(position).getId());
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
    }

    private void updateDateText() {
        String today = new SimpleDateFormat("EEEE, MMMM dd, yyyy", Locale.getDefault()).format(new Date());
        dateText.setText(today);
    }

    private void loadChildrenData() {
        if (userId == null) return;
        
        databaseReference.child("users").child(userId).child("children")
            .addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    childrenList.clear();
                    childAdapter.clear();
                    childAdapter.notifyDataSetChanged();
                    hasLoadedInitialSummary = false;

                    if (!dataSnapshot.exists()) {
                        distanceText.setText("0.0 km");
                        lastSeenText.setText("Unknown");
                        timelineItems.clear();
                        timelineAdapter.notifyDataSetChanged();
                        return;
                    }

                    for (DataSnapshot childSnapshot : dataSnapshot.getChildren()) {
                        String childId = childSnapshot.getKey();
                        if (childId != null) {
                            fetchChildProfile(childId);
                        }
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    Toast.makeText(DailySummaryActivity.this, "Failed to load children data", Toast.LENGTH_SHORT).show();
                }
            });
    }

    private void fetchChildProfile(String childId) {
        databaseReference.child("users").child(childId)
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    String childEmail = snapshot.child("email").getValue(String.class);
                    String childName = snapshot.child("name").getValue(String.class);
                    if ((childName == null || childName.isEmpty()) && childEmail != null && childEmail.contains("@")) {
                        childName = childEmail.split("@")[0];
                    }
                    if (childName == null) {
                        childName = "Child";
                    }
                    Boolean isActive = snapshot.child("is_active").getValue(Boolean.class);

                    ParentDashboardActivity.ChildInfo info = new ParentDashboardActivity.ChildInfo(
                        childId,
                        childName,
                        childEmail != null ? childEmail : "",
                        isActive != null ? isActive : false
                    );
                    upsertChildInfo(info);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Toast.makeText(DailySummaryActivity.this, "Failed to load child details", Toast.LENGTH_SHORT).show();
                }
            });
    }

    private void upsertChildInfo(ParentDashboardActivity.ChildInfo childInfo) {
        boolean updated = false;
        for (int i = 0; i < childrenList.size(); i++) {
            if (childrenList.get(i).getId().equals(childInfo.getId())) {
                childrenList.set(i, childInfo);
                updated = true;
                break;
            }
        }
        if (!updated) {
            childrenList.add(childInfo);
        }

        List<String> names = new ArrayList<>();
        for (ParentDashboardActivity.ChildInfo info : childrenList) {
            names.add(info.getName());
        }
        childAdapter.clear();
        childAdapter.addAll(names);
        childAdapter.notifyDataSetChanged();

        if (!childrenList.isEmpty() && !hasLoadedInitialSummary) {
            hasLoadedInitialSummary = true;
            loadChildSummary(childrenList.get(0).getId());
            childSpinner.setSelection(0);
        }
    }

    private void loadChildSummary(String childId) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        
        // Load daily statistics
        databaseReference.child("daily_statistics").child(childId).child(today)
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        Double distance = dataSnapshot.child("distance").getValue(Double.class);
                        if (distance != null) {
                            distanceText.setText(String.format("%.2f km", distance / 1000.0));
                        } else {
                            distanceText.setText("0.0 km");
                        }
                    } else {
                        distanceText.setText("0.0 km");
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    distanceText.setText("0.0 km");
                }
            });
        
        // Load last seen
        databaseReference.child("users").child(childId).child("last_seen")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        Long lastSeen = dataSnapshot.getValue(Long.class);
                        if (lastSeen != null) {
                            lastSeenText.setText(formatLastSeen(lastSeen));
                        } else {
                            lastSeenText.setText("Unknown");
                        }
                    } else {
                        lastSeenText.setText("Unknown");
                    }
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    lastSeenText.setText("Unknown");
                }
            });
        
        // Load timeline
        loadTimeline(childId);
    }

    private void loadTimeline(String childId) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        
        databaseReference.child("location_history").child(childId)
            .orderByChild("timestamp")
            .startAt(getStartOfDay())
            .endAt(getEndOfDay())
            .limitToLast(20)
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    timelineItems.clear();
                    
                    for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                        Long timestamp = snapshot.child("timestamp").getValue(Long.class);
                        Double latitude = snapshot.child("latitude").getValue(Double.class);
                        Double longitude = snapshot.child("longitude").getValue(Double.class);
                        Float accuracy = snapshot.child("accuracy").getValue(Float.class);
                        
                        if (timestamp != null && latitude != null && longitude != null) {
                            TimelineItem item = new TimelineItem(
                                timestamp,
                                latitude,
                                longitude,
                                accuracy != null ? accuracy : 0.0f
                            );
                            timelineItems.add(item);
                        }
                    }
                    
                    timelineAdapter.notifyDataSetChanged();
                }
                
                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    Toast.makeText(DailySummaryActivity.this, "Failed to load timeline", Toast.LENGTH_SHORT).show();
                }
            });
    }

    private long getStartOfDay() {
        Date today = new Date();
        today.setHours(0);
        today.setMinutes(0);
        today.setSeconds(0);
        return today.getTime();
    }

    private long getEndOfDay() {
        Date today = new Date();
        today.setHours(23);
        today.setMinutes(59);
        today.setSeconds(59);
        return today.getTime();
    }

    private String formatLastSeen(Long timestamp) {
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

    private void refreshData() {
        if (!childrenList.isEmpty()) {
            int selectedPosition = childSpinner.getSelectedItemPosition();
            if (selectedPosition >= 0 && selectedPosition < childrenList.size()) {
                loadChildSummary(childrenList.get(selectedPosition).getId());
            }
        }
        Toast.makeText(this, "Data refreshed", Toast.LENGTH_SHORT).show();
    }

    private void shareSummary() {
        if (childrenList.isEmpty()) {
            Toast.makeText(this, "No children data to share", Toast.LENGTH_SHORT).show();
            return;
        }
        
        int selectedPosition = childSpinner.getSelectedItemPosition();
        if (selectedPosition < 0 || selectedPosition >= childrenList.size()) {
            Toast.makeText(this, "Please select a child", Toast.LENGTH_SHORT).show();
            return;
        }
        
        ParentDashboardActivity.ChildInfo selectedChild = childrenList.get(selectedPosition);
        String summary = createSummaryText(selectedChild);
        
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, summary);
        startActivity(Intent.createChooser(shareIntent, "Share Daily Summary"));
    }

    private String createSummaryText(ParentDashboardActivity.ChildInfo child) {
        StringBuilder summary = new StringBuilder();
        summary.append("📊 Daily Summary for ").append(child.getName()).append("\n\n");
        summary.append("📅 Date: ").append(dateText.getText()).append("\n");
        summary.append("📍 Distance Traveled: ").append(distanceText.getText()).append("\n");
        summary.append("⏰ Last Seen: ").append(lastSeenText.getText()).append("\n\n");
        summary.append("📱 Generated by Silent Guardian App");
        
        return summary.toString();
    }

    // TimelineItem class
    public static class TimelineItem {
        private long timestamp;
        private double latitude;
        private double longitude;
        private float accuracy;

        public TimelineItem(long timestamp, double latitude, double longitude, float accuracy) {
            this.timestamp = timestamp;
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracy = accuracy;
        }

        public long getTimestamp() { return timestamp; }
        public double getLatitude() { return latitude; }
        public double getLongitude() { return longitude; }
        public float getAccuracy() { return accuracy; }
    }

    // TimelineAdapter class
    public static class TimelineAdapter extends RecyclerView.Adapter<TimelineAdapter.TimelineViewHolder> {
        private List<TimelineItem> items;

        public TimelineAdapter(List<TimelineItem> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public TimelineViewHolder onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
            android.view.View view = android.view.LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new TimelineViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull TimelineViewHolder holder, int position) {
            TimelineItem item = items.get(position);
            
            String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(item.getTimestamp()));
            String location = String.format("%.6f, %.6f", item.getLatitude(), item.getLongitude());
            
            holder.timeText.setText(time);
            holder.locationText.setText(location);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        public static class TimelineViewHolder extends RecyclerView.ViewHolder {
            TextView timeText, locationText;

            public TimelineViewHolder(@NonNull android.view.View itemView) {
                super(itemView);
                timeText = itemView.findViewById(android.R.id.text1);
                locationText = itemView.findViewById(android.R.id.text2);
            }
        }
    }
}
