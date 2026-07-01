package com.edutrack.lockdown;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class DialerActivity extends Activity {
    private TextView numberDisplay;
    private String currentNumber = "";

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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.setBackgroundColor(0xff0f172a); // slate 900
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("EduTrack Dialer");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setPadding(0, 0, 0, dp(16));
        root.addView(title);

        numberDisplay = new TextView(this);
        numberDisplay.setTextSize(32);
        numberDisplay.setTextColor(Color.WHITE);
        numberDisplay.setGravity(Gravity.CENTER);
        numberDisplay.setSingleLine(true);
        numberDisplay.setBackground(rounded(0xff1e293b, dp(16))); // slate 800
        numberDisplay.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams displayParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(80)
        );
        displayParams.setMargins(0, 0, 0, dp(24));
        numberDisplay.setLayoutParams(displayParams);
        root.addView(numberDisplay);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        grid.setRowCount(4);
        grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);
        grid.setUseDefaultMargins(false);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.0f
        );
        grid.setLayoutParams(gridParams);

        String[] keys = {
                "1", "2", "3",
                "4", "5", "6",
                "7", "8", "9",
                "*", "0", "#"
        };

        for (String key : keys) {
            Button btn = createKeyButton(key, view -> {
                currentNumber += key;
                updateDisplay();
            });
            grid.addView(btn);
        }
        root.addView(grid);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(70)
        );
        actionParams.setMargins(0, dp(16), 0, 0);
        actionRow.setLayoutParams(actionParams);

        Button exitBtn = createActionButton("Exit", 0xffef4444, view -> finish());
        Button deleteBtn = createActionButton("⌫", 0xff475569, view -> {
            if (currentNumber.length() > 0) {
                currentNumber = currentNumber.substring(0, currentNumber.length() - 1);
                updateDisplay();
            }
        });
        Button callBtn = createActionButton("Call", 0xff10b981, view -> makePhoneCall());

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f);
        btnParams.setMargins(dp(6), 0, dp(6), 0);
        exitBtn.setLayoutParams(btnParams);
        deleteBtn.setLayoutParams(btnParams);
        callBtn.setLayoutParams(btnParams);

        actionRow.addView(exitBtn);
        actionRow.addView(deleteBtn);
        actionRow.addView(callBtn);
        root.addView(actionRow);

        setContentView(root);
    }

    private void updateDisplay() {
        numberDisplay.setText(currentNumber);
    }

    private Button createKeyButton(String text, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(26);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(Color.WHITE);
        btn.setBackground(rounded(0xff1e293b, dp(12)));
        btn.setOnClickListener(listener);

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = 0;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.setMargins(dp(6), dp(6), dp(6), dp(6));
        btn.setLayoutParams(params);

        return btn;
    }

    private Button createActionButton(String text, int color, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(18);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(Color.WHITE);
        btn.setBackground(rounded(color, dp(14)));
        btn.setOnClickListener(listener);
        return btn;
    }

    private void makePhoneCall() {
        if (currentNumber.trim().isEmpty()) {
            Toast.makeText(this, "Enter a number first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            Intent intent = new Intent(Intent.ACTION_CALL);
            intent.setData(Uri.parse("tel:" + Uri.encode(currentNumber)));
            startActivity(intent);
        } else {
            // fallback to action dial
            Intent intent = new Intent(Intent.ACTION_DIAL);
            intent.setData(Uri.parse("tel:" + Uri.encode(currentNumber)));
            startActivity(intent);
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
