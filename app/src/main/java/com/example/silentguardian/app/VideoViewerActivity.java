package com.example.silentguardian.app;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.MediaController;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class VideoViewerActivity extends AppCompatActivity {

    private VideoView videoView;
    private ProgressBar loadingProgressBar;
    private TextView errorText;
    private String videoUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_viewer);
        
        // Get video URL from intent
        videoUrl = getIntent().getStringExtra("videoUrl");
        if (videoUrl == null || videoUrl.isEmpty()) {
            Toast.makeText(this, "No video URL provided", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        
        // Initialize views
        videoView = findViewById(R.id.videoView);
        loadingProgressBar = findViewById(R.id.loadingProgressBar);
        errorText = findViewById(R.id.errorText);
        
        // Setup video player
        setupVideoView();
    }
    
    private void setupVideoView() {
        MediaController mediaController = new MediaController(this);
        mediaController.setAnchorView(videoView);
        videoView.setMediaController(mediaController);
        
        try {
            Uri videoUri = Uri.parse(videoUrl);
            videoView.setVideoURI(videoUri);
            
            videoView.setOnPreparedListener(mp -> {
                loadingProgressBar.setVisibility(View.GONE);
                videoView.setVisibility(View.VISIBLE);
                videoView.start();
                android.util.Log.d("VideoViewer", "Video started playing");
            });
            
            videoView.setOnErrorListener((mp, what, extra) -> {
                android.util.Log.e("VideoViewer", "Video error: what=" + what + ", extra=" + extra);
                loadingProgressBar.setVisibility(View.GONE);
                errorText.setVisibility(View.VISIBLE);
                errorText.setText("Error playing video. Please check your internet connection.");
                Toast.makeText(this, "Error playing video", Toast.LENGTH_SHORT).show();
                return true;
            });
            
            videoView.setOnCompletionListener(mp -> {
                android.util.Log.d("VideoViewer", "Video playback completed");
            });
            
        } catch (Exception e) {
            android.util.Log.e("VideoViewer", "Failed to setup video: " + e.getMessage());
            loadingProgressBar.setVisibility(View.GONE);
            errorText.setVisibility(View.VISIBLE);
            errorText.setText("Failed to load video: " + e.getMessage());
            Toast.makeText(this, "Failed to load video: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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
        // VideoView will resume automatically when activity resumes
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (videoView != null) {
            videoView.stopPlayback();
        }
    }
}

