package com.edutrack.lockdown;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

public class TelemetryService extends Service {
    private static final String CHANNEL_ID = "edutrack_lockdown";
    private static final long TELEMETRY_INTERVAL_MS = 2L * 60L * 1000L;
    private static final long POLICY_INTERVAL_MS = 15L * 1000L;
    private static final long LOCATION_MIN_TIME_MS = 60L * 1000L;
    private static final float LOCATION_MIN_DISTANCE_M = 10f;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationManager locationManager;
    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
        }
    };

    private final Runnable uploadTelemetry = new Runnable() {
        @Override
        public void run() {
            new Thread(() -> {
                try {
                    if (!AppConfig.isPaired(TelemetryService.this)) return;
                    ApiClient.postTelemetry(TelemetryService.this, TelemetryCollector.collect(TelemetryService.this));
                    syncPolicyAndRefreshIfNeeded();
                } catch (Exception ignored) {
                }
            }).start();
            handler.postDelayed(this, TELEMETRY_INTERVAL_MS);
        }
    };

    private final Runnable syncPolicy = new Runnable() {
        @Override
        public void run() {
            new Thread(() -> {
                try {
                    if (AppConfig.isPaired(TelemetryService.this)) {
                        syncPolicyAndRefreshIfNeeded();
                    }
                } catch (Exception ignored) {
                }
            }).start();
            handler.postDelayed(this, POLICY_INTERVAL_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(10, notification());
        startLocationUpdates();
        handler.post(uploadTelemetry);
        handler.post(syncPolicy);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startLocationUpdates();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(uploadTelemetry);
        handler.removeCallbacks(syncPolicy);
        stopLocationUpdates();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "EduTrack monitoring",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.createNotificationChannel(channel);
    }

    private Notification notification() {
        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("EduTrack Lockdown")
                .setContentText("Monitoring student device policy and usage")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build();
    }

    private void startLocationUpdates() {
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                && !hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            return;
        }
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager == null) return;
        requestProvider(LocationManager.NETWORK_PROVIDER);
        requestProvider(LocationManager.GPS_PROVIDER);
    }

    private void requestProvider(String provider) {
        try {
            locationManager.requestLocationUpdates(
                    provider,
                    LOCATION_MIN_TIME_MS,
                    LOCATION_MIN_DISTANCE_M,
                    locationListener
            );
        } catch (RuntimeException ignored) {
        }
    }

    private void stopLocationUpdates() {
        if (locationManager == null) return;
        try {
            locationManager.removeUpdates(locationListener);
        } catch (RuntimeException ignored) {
        }
    }

    private boolean hasPermission(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void syncPolicyAndRefreshIfNeeded() throws Exception {
        boolean wasLocked = AppConfig.lockdownEnabled(this);
        String oldWallpaper = AppConfig.lockdownWallpaperUrl(this);
        boolean shouldLock = ApiClient.syncPolicy(this);
        WallpaperStore.ensureDownloaded(this);
        if (shouldLock || wasLocked != shouldLock || !oldWallpaper.equals(AppConfig.lockdownWallpaperUrl(this))) {
            Intent launch = new Intent(this, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(launch);
        }
    }
}
