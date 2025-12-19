package com.example.silentguardian.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

import androidx.appcompat.app.AppCompatDelegate;

public class ThemeManager {
    private static final String PREF_NAME = "SilentGuardianPrefs";
    private static final String KEY_THEME_MODE = "theme_mode";
    
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";
    public static final String THEME_SYSTEM = "system";
    
    /**
     * Apply the saved theme preference
     */
    public static void applyTheme(Context context) {
        String themeMode = getThemeMode(context);
        applyTheme(context, themeMode);
    }
    
    /**
     * Apply a specific theme mode
     */
    public static void applyTheme(Context context, String themeMode) {
        int mode;
        switch (themeMode) {
            case THEME_LIGHT:
                mode = AppCompatDelegate.MODE_NIGHT_NO;
                break;
            case THEME_DARK:
                mode = AppCompatDelegate.MODE_NIGHT_YES;
                break;
            case THEME_SYSTEM:
            default:
                mode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
                break;
        }
        AppCompatDelegate.setDefaultNightMode(mode);
    }
    
    /**
     * Get the current theme mode preference
     */
    public static String getThemeMode(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_THEME_MODE, THEME_SYSTEM);
    }
    
    /**
     * Save the theme mode preference
     */
    public static void saveThemeMode(Context context, String themeMode) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_THEME_MODE, themeMode).apply();
    }
    
    /**
     * Check if device is in dark mode
     */
    public static boolean isDarkMode(Context context) {
        int nightModeFlags = context.getResources().getConfiguration().uiMode &
                Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }
    
    /**
     * Get the current theme mode display name
     */
    public static String getThemeModeDisplayName(Context context) {
        String mode = getThemeMode(context);
        switch (mode) {
            case THEME_LIGHT:
                return "Light Mode";
            case THEME_DARK:
                return "Dark Mode";
            case THEME_SYSTEM:
            default:
                return "Follow System";
        }
    }
}

