package com.example.silentguardian.app;

import android.net.Uri;
import android.os.Bundle;
import android.widget.MediaController;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;

public class VideoPlayerActivity extends AppCompatActivity {

    private VideoView videoView;
    private String videoUrl;
    private String childName;
    private String videoId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_player);

        // Get video URL from intent
        videoUrl = getIntent().getStringExtra("videoUrl");
        videoId = getIntent().getStringExtra("videoId");
        childName = getIntent().getStringExtra("childName");

        if (videoUrl == null || videoUrl.isEmpty()) {
            Toast.makeText(this, "Video URL not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Set title
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Evidence Video" + (childName != null ? " - " + childName : ""));
        }

        // Initialize VideoView
        videoView = findViewById(R.id.videoView);
        if (videoView == null) {
            Toast.makeText(this, "VideoView not found in layout", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Setup MediaController
        MediaController mediaController = new MediaController(this);
        mediaController.setAnchorView(videoView);
        videoView.setMediaController(mediaController);

        // Load and play video
        try {
            Uri videoUri = Uri.parse(videoUrl);
            videoView.setVideoURI(videoUri);
            
            videoView.setOnPreparedListener(mp -> {
                videoView.start();
                Toast.makeText(VideoPlayerActivity.this, "Playing video...", Toast.LENGTH_SHORT).show();
            });
            
            videoView.setOnErrorListener((mp, what, extra) -> {
                Toast.makeText(VideoPlayerActivity.this, "Error playing video", Toast.LENGTH_SHORT).show();
                return true;
            });
            
            videoView.setOnCompletionListener(mp -> {
                Toast.makeText(VideoPlayerActivity.this, "Video playback completed", Toast.LENGTH_SHORT).show();
            });
            
        } catch (Exception e) {
            Toast.makeText(this, "Error loading video: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (videoView != null && videoView.isPlaying()) {
            videoView.pause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Video will resume if it was playing
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (videoView != null) {
            videoView.stopPlayback();
        }
    }
}

