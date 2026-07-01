package com.edutrack.lockdown;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class GalleryActivity extends Activity {
    private GridLayout gridLayout;
    private FrameLayout fullscreenOverlay;
    private ImageView fullscreenImage;
    private TextView emptyText;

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
        root.setBackgroundColor(0xff0f172a); // slate 900

        LinearLayout mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(dp(16), dp(16), dp(16), dp(16));
        root.addView(mainLayout);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(12));

        TextView title = new TextView(this);
        title.setText("EduTrack Gallery");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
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

        mainLayout.addView(header);

        // Scroll Container
        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.0f
        );
        scroll.setLayoutParams(scrollParams);
        mainLayout.addView(scroll);

        // Grid Layout
        gridLayout = new GridLayout(this);
        gridLayout.setColumnCount(3);
        gridLayout.setPadding(0, dp(8), 0, dp(8));
        scroll.addView(gridLayout);

        emptyText = new TextView(this);
        emptyText.setText("No photos in gallery yet. Take photos using the Camera first.");
        emptyText.setTextColor(0xff64748b);
        emptyText.setTextSize(16);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(24), dp(48), dp(24), dp(24));
        mainLayout.addView(emptyText);

        // Fullscreen overlay
        fullscreenOverlay = new FrameLayout(this);
        fullscreenOverlay.setBackgroundColor(Color.BLACK);
        fullscreenOverlay.setVisibility(View.GONE);
        fullscreenOverlay.setOnClickListener(v -> fullscreenOverlay.setVisibility(View.GONE));
        
        fullscreenImage = new ImageView(this);
        fullscreenImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams imgParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        );
        fullscreenOverlay.addView(fullscreenImage, imgParams);

        // Close Overlay Button
        Button closeOverlayBtn = new Button(this);
        closeOverlayBtn.setText("✕ Close");
        closeOverlayBtn.setTextColor(Color.WHITE);
        closeOverlayBtn.setBackground(rounded(0x88000000, dp(10)));
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.RIGHT
        );
        closeParams.setMargins(0, dp(24), dp(24), 0);
        closeOverlayBtn.setLayoutParams(closeParams);
        closeOverlayBtn.setOnClickListener(v -> fullscreenOverlay.setVisibility(View.GONE));
        fullscreenOverlay.addView(closeOverlayBtn);

        root.addView(fullscreenOverlay);

        setContentView(root);
        loadPhotos();
    }

    private void loadPhotos() {
        gridLayout.removeAllViews();
        File dir = new File(getExternalCacheDir(), "camera");
        if (!dir.exists() || !dir.isDirectory()) {
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        File[] files = dir.listFiles((dir1, name) -> name.toLowerCase().endsWith(".jpg") || name.toLowerCase().endsWith(".jpeg"));
        if (files == null || files.length == 0) {
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        emptyText.setVisibility(View.GONE);
        int screenWidth = getResources().getDisplayMetrics().widthPixels - dp(32); // subtract paddings
        int tileSize = screenWidth / 3 - dp(8);

        for (File file : files) {
            ImageView tile = new ImageView(this);
            tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.setBackgroundColor(0xff1e293b);
            tile.setClickable(true);

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = tileSize;
            params.height = tileSize;
            params.setMargins(dp(4), dp(4), dp(4), dp(4));
            tile.setLayoutParams(params);

            // Load bitmap asynchronously
            new Thread(() -> {
                try {
                    // Decode bounds to scale down the image for thumbnail
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(file.getAbsolutePath(), options);
                    
                    options.inSampleSize = calculateInSampleSize(options, tileSize, tileSize);
                    options.inJustDecodeBounds = false;
                    
                    Bitmap thumb = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
                    runOnUiThread(() -> {
                        tile.setImageBitmap(thumb);
                        tile.setOnClickListener(v -> showFullscreen(file.getAbsolutePath()));
                    });
                } catch (Exception ignored) {}
            }).start();

            gridLayout.addView(tile);
        }
    }

    private void showFullscreen(String path) {
        Bitmap fullBmp = BitmapFactory.decodeFile(path);
        if (fullBmp != null) {
            fullscreenImage.setImageBitmap(fullBmp);
            fullscreenOverlay.setVisibility(View.VISIBLE);
        } else {
            Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
        }
    }

    private int calculateInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        final int height = options.outHeight;
        final int width = options.outWidth;
        int inSampleSize = 1;

        if (height > reqHeight || width > reqWidth) {
            final int halfHeight = height / 2;
            final int halfWidth = width / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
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
