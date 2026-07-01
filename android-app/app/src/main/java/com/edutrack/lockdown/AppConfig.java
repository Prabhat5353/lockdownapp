package com.edutrack.lockdown;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

final class AppConfig {
    private static final String PREFS = "edutrack_config";
    private static final String KEY_API_BASE = "api_base";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_DEVICE_TOKEN = "device_token";
    private static final String KEY_STUDENT_ID = "student_id";
    private static final String KEY_ALLOWED_APPS = "allowed_apps";
    private static final String KEY_LOCKDOWN_ENABLED = "lockdown_enabled";
    private static final String KEY_ALLOW_WIFI = "allow_wifi";
    private static final String KEY_ALLOW_BRIGHTNESS = "allow_brightness";
    private static final String KEY_ALLOW_MOBILE_NETWORK = "allow_mobile_network";
    private static final String KEY_ALLOW_CALLING = "allow_calling";
    private static final String KEY_LOCKDOWN_WALLPAPER_URL = "lockdown_wallpaper_url";
    private static final String KEY_SETTINGS_ALLOWED_UNTIL = "settings_allowed_until";
    private static final String KEY_ACADEMIC_MARKS = "academic_marks";

    private AppConfig() {
    }

    static String apiBase(Context context) {
        return prefs(context).getString(KEY_API_BASE, "https://edutrack2-82lc.onrender.com");
    }

    static String apiKey(Context context) {
        return prefs(context).getString(KEY_API_KEY, "dev-edutrack-key");
    }

    static String deviceId(Context context) {
        String existing = prefs(context).getString(KEY_DEVICE_ID, null);
        if (existing != null && !existing.isEmpty()) return existing;
        String generated = "android-" + Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ANDROID_ID
        );
        prefs(context).edit().putString(KEY_DEVICE_ID, generated).apply();
        return generated;
    }

    static String deviceToken(Context context) {
        return prefs(context).getString(KEY_DEVICE_TOKEN, "");
    }

    static void setDeviceToken(Context context, String deviceToken) {
        prefs(context).edit().putString(KEY_DEVICE_TOKEN, trim(deviceToken)).apply();
    }

    static boolean isPaired(Context context) {
        return !deviceToken(context).isEmpty();
    }

    static String studentId(Context context) {
        return prefs(context).getString(KEY_STUDENT_ID, "student-demo");
    }

    static void setStudentId(Context context, String studentId) {
        prefs(context).edit().putString(KEY_STUDENT_ID, trim(studentId)).apply();
    }

    static String allowedApps(Context context) {
        return prefs(context).getString(KEY_ALLOWED_APPS, "");
    }

    static void setAllowedApps(Context context, String allowedApps) {
        prefs(context).edit().putString(KEY_ALLOWED_APPS, trim(allowedApps)).apply();
    }

    static String joinPackages(org.json.JSONArray apps) {
        StringBuilder value = new StringBuilder();
        if (apps == null) return "";
        for (int i = 0; i < apps.length(); i += 1) {
            String packageName = apps.optString(i, "").trim();
            if (packageName.isEmpty()) continue;
            if (value.length() > 0) value.append(",");
            value.append(packageName);
        }
        return value.toString();
    }

    static boolean allowWifi(Context context) {
        return prefs(context).getBoolean(KEY_ALLOW_WIFI, true);
    }

    static boolean allowBrightness(Context context) {
        return prefs(context).getBoolean(KEY_ALLOW_BRIGHTNESS, true);
    }

    static boolean allowMobileNetwork(Context context) {
        return prefs(context).getBoolean(KEY_ALLOW_MOBILE_NETWORK, true);
    }

    static boolean allowCalling(Context context) {
        return prefs(context).getBoolean(KEY_ALLOW_CALLING, true);
    }

    static String lockdownWallpaperUrl(Context context) {
        return prefs(context).getString(KEY_LOCKDOWN_WALLPAPER_URL, "");
    }

    static void setLockdownWallpaperUrl(Context context, String wallpaperUrl) {
        prefs(context).edit().putString(KEY_LOCKDOWN_WALLPAPER_URL, trim(wallpaperUrl)).apply();
    }

    static String academicMarks(Context context) {
        return prefs(context).getString(KEY_ACADEMIC_MARKS, "[]");
    }

    static void setAcademicMarks(Context context, String marksJson) {
        prefs(context).edit().putString(KEY_ACADEMIC_MARKS, trim(marksJson).isEmpty() ? "[]" : marksJson).apply();
    }

    static String phonepeTransactions(Context context) {
        return prefs(context).getString("phonepe_transactions", "[]");
    }

    static void setPhonepeTransactions(Context context, String json) {
        prefs(context).edit().putString("phonepe_transactions", trim(json).isEmpty() ? "[]" : json).apply();
    }

    static String smsTransactions(Context context) {
        return prefs(context).getString("sms_transactions", "[]");
    }

    static void setSmsTransactions(Context context, String json) {
        prefs(context).edit().putString("sms_transactions", trim(json).isEmpty() ? "[]" : json).apply();
    }

    static void saveSmsTransaction(Context context, double amount, String type, String details, long timestamp) {
        try {
            org.json.JSONArray existing = new org.json.JSONArray(smsTransactions(context));
            org.json.JSONArray updated = new org.json.JSONArray();
            int startIdx = Math.max(0, existing.length() - 49);
            for (int i = startIdx; i < existing.length(); i++) {
                updated.put(existing.get(i));
            }
            org.json.JSONObject tx = new org.json.JSONObject();
            tx.put("amount", amount);
            tx.put("type", type);
            tx.put("details", details);
            tx.put("timestamp", timestamp);
            updated.put(tx);
            setSmsTransactions(context, updated.toString());
        } catch (Exception ignored) {
        }
    }

    static String academicPrediction(Context context) {
        return prefs(context).getString("academic_prediction", "{}");
    }

    static void setAcademicPrediction(Context context, String json) {
        prefs(context).edit().putString("academic_prediction", trim(json).isEmpty() ? "{}" : json).apply();
    }

    static void allowSettingsTemporarily(Context context, long millis) {
        prefs(context).edit()
                .putLong(KEY_SETTINGS_ALLOWED_UNTIL, System.currentTimeMillis() + millis)
                .apply();
    }

    static boolean settingsTemporarilyAllowed(Context context) {
        return prefs(context).getLong(KEY_SETTINGS_ALLOWED_UNTIL, 0L) > System.currentTimeMillis();
    }

    static void setAllowedSettings(
            Context context,
            boolean allowWifi,
            boolean allowBrightness,
            boolean allowMobileNetwork,
            boolean allowCalling
    ) {
        prefs(context).edit()
                .putBoolean(KEY_ALLOW_WIFI, allowWifi)
                .putBoolean(KEY_ALLOW_BRIGHTNESS, allowBrightness)
                .putBoolean(KEY_ALLOW_MOBILE_NETWORK, allowMobileNetwork)
                .putBoolean(KEY_ALLOW_CALLING, allowCalling)
                .apply();
    }

    static boolean lockdownEnabled(Context context) {
        return prefs(context).getBoolean(KEY_LOCKDOWN_ENABLED, false);
    }

    static void setLockdownEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_LOCKDOWN_ENABLED, enabled).apply();
    }

    static boolean isOnboardingComplete(Context context) {
        return prefs(context).getBoolean("onboarding_complete", false);
    }

    static void setOnboardingComplete(Context context, boolean complete) {
        prefs(context).edit().putBoolean("onboarding_complete", complete).apply();
    }

    static String erpEmail(Context context) {
        return prefs(context).getString("erp_email", "");
    }

    static void setErpEmail(Context context, String email) {
        prefs(context).edit().putString("erp_email", trim(email)).apply();
    }

    static String erpPassword(Context context) {
        return prefs(context).getString("erp_password", "");
    }

    static void setErpPassword(Context context, String password) {
        prefs(context).edit().putString("erp_password", trim(password)).apply();
    }

    static void save(Context context, String apiBase, String apiKey, String studentId, String allowedApps) {
        prefs(context).edit()
                .putString(KEY_API_BASE, trim(apiBase))
                .putString(KEY_API_KEY, trim(apiKey))
                .putString(KEY_STUDENT_ID, trim(studentId))
                .putString(KEY_ALLOWED_APPS, trim(allowedApps))
                .apply();
    }

    static int getLaunchCount(Context context, String packageName) {
        return prefs(context).getInt("launch_count_" + packageName, 0);
    }

    static void incrementLaunchCount(Context context, String packageName) {
        int current = getLaunchCount(context, packageName);
        prefs(context).edit().putInt("launch_count_" + packageName, current + 1).apply();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
