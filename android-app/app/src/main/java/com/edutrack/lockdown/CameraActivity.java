package com.edutrack.lockdown;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public class CameraActivity extends Activity implements SurfaceHolder.Callback {
    private Camera camera;
    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private ImageView photoPreview;
    private FrameLayout previewContainer;
    private boolean isPreviewing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        surfaceView = new SurfaceView(this);
        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(this);
        root.addView(surfaceView);

        // Header overlay
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setBackgroundColor(0x88000000);
        header.setPadding(dp(16), dp(12), dp(16), dp(12));
        header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams headerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
        );
        header.setLayoutParams(headerParams);

        TextView title = new TextView(this);
        title.setText("EduTrack Camera");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        title.setLayoutParams(titleParams);
        header.addView(title);

        Button exitBtn = new Button(this);
        exitBtn.setText("Exit");
        exitBtn.setTextColor(Color.WHITE);
        exitBtn.setBackground(rounded(0xffef4444, dp(8)));
        exitBtn.setAllCaps(false);
        exitBtn.setOnClickListener(v -> finish());
        header.addView(exitBtn);

        root.addView(header);

        // Capture button overlay
        FrameLayout bottomContainer = new FrameLayout(this);
        bottomContainer.setPadding(0, 0, 0, dp(32));
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
        );
        bottomContainer.setLayoutParams(bottomParams);

        View captureBtn = new View(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.WHITE);
        circle.setStroke(dp(6), 0xffcbd5e1);
        captureBtn.setBackground(circle);
        FrameLayout.LayoutParams captureParams = new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER);
        captureBtn.setLayoutParams(captureParams);
        captureBtn.setOnClickListener(v -> takePicture());
        bottomContainer.addView(captureBtn);

        root.addView(bottomContainer);

        // Captured Photo Preview overlay
        photoPreview = new ImageView(this);
        photoPreview.setBackgroundColor(Color.BLACK);
        photoPreview.setVisibility(View.GONE);
        FrameLayout.LayoutParams previewParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        );
        photoPreview.setLayoutParams(previewParams);
        root.addView(photoPreview);

        setContentView(root);
    }

    private void takePicture() {
        if (camera == null || !isPreviewing) return;
        try {
            camera.takePicture(null, null, (data, cam) -> {
                isPreviewing = false;
                new Thread(() -> {
                    try {
                        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                        // Rotate bitmap as back camera is rotated usually
                        Matrix matrix = new Matrix();
                        matrix.postRotate(90);
                        Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);

                        // Save image to cache directory
                        File dir = new File(getExternalCacheDir(), "camera");
                        if (!dir.exists()) dir.mkdirs();
                        File photoFile = new File(dir, "pic_" + System.currentTimeMillis() + ".jpg");
                        try (FileOutputStream out = new FileOutputStream(photoFile)) {
                            rotated.compress(Bitmap.CompressFormat.JPEG, 90, out);
                        }

                        runOnUiThread(() -> {
                            photoPreview.setImageBitmap(rotated);
                            photoPreview.setVisibility(View.VISIBLE);
                            Toast.makeText(CameraActivity.this, "Photo saved: " + photoFile.getName(), Toast.LENGTH_SHORT).show();

                            // Auto close preview after 3 seconds
                            photoPreview.postDelayed(() -> {
                                photoPreview.setVisibility(View.GONE);
                                try {
                                    if (camera != null) {
                                        camera.startPreview();
                                        isPreviewing = true;
                                    }
                                } catch (Exception ignored) {}
                            }, 3000);
                        });
                    } catch (Exception e) {
                        runOnUiThread(() -> {
                            Toast.makeText(CameraActivity.this, "Failed to save: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            resetCameraPreview();
                        });
                    }
                }).start();
            });
        } catch (Exception error) {
            Toast.makeText(this, "Capture failed: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            resetCameraPreview();
        }
    }

    private void resetCameraPreview() {
        try {
            if (camera != null) {
                camera.startPreview();
                isPreviewing = true;
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        try {
            camera = Camera.open();
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(holder);
            camera.startPreview();
            isPreviewing = true;
        } catch (Exception e) {
            Toast.makeText(this, "Camera open failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (surfaceHolder.getSurface() == null || camera == null) return;
        try {
            camera.stopPreview();
            isPreviewing = false;
        } catch (Exception ignored) {}

        try {
            Camera.Parameters parameters = camera.getParameters();
            // set continuous autofocus if supported
            if (parameters.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(parameters);
            camera.setPreviewDisplay(surfaceHolder);
            camera.startPreview();
            isPreviewing = true;
        } catch (Exception e) {
            try {
                camera.startPreview();
                isPreviewing = true;
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        if (camera != null) {
            camera.stopPreview();
            camera.release();
            camera = null;
            isPreviewing = false;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (camera != null) {
            camera.stopPreview();
            camera.release();
            camera = null;
            isPreviewing = false;
        }
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
