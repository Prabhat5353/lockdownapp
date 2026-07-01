package com.edutrack.lockdown;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class KeyboardActivity extends Activity {
    private EditText notepad;
    private boolean isUppercase = true;
    private LinearLayout keyboardLayout;

    private final String[][] qwertyLayout = {
            {"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"},
            {"A", "S", "D", "F", "G", "H", "J", "K", "L"},
            {"↑", "Z", "X", "C", "V", "B", "N", "M", "⌫"}
    };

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
        root.setPadding(dp(16), dp(16), dp(16), dp(16));
        root.setBackgroundColor(0xff0f172a); // slate 900

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(12));

        TextView title = new TextView(this);
        title.setText("EduTrack Notepad & Keyboard");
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

        // Notepad screen
        notepad = new EditText(this);
        notepad.setHint("Tap keys below to type in this notepad...");
        notepad.setHintTextColor(0xff64748b);
        notepad.setTextColor(Color.WHITE);
        notepad.setTextSize(18);
        notepad.setGravity(Gravity.TOP);
        notepad.setBackground(rounded(0xff1e293b, dp(12)));
        notepad.setPadding(dp(16), dp(16), dp(16), dp(16));
        // Disable system keyboard
        notepad.setShowSoftInputOnFocus(false);
        notepad.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.0f
        );
        noteParams.setMargins(0, 0, 0, dp(16));
        notepad.setLayoutParams(noteParams);
        root.addView(notepad);

        // Custom Keyboard Area
        keyboardLayout = new LinearLayout(this);
        keyboardLayout.setOrientation(LinearLayout.VERTICAL);
        keyboardLayout.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams kbContainerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        keyboardLayout.setLayoutParams(kbContainerParams);

        buildKeyboard();
        root.addView(keyboardLayout);

        setContentView(root);
    }

    private void buildKeyboard() {
        keyboardLayout.removeAllViews();

        // Standard QWERTY rows
        for (String[] row : qwertyLayout) {
            LinearLayout rowLayout = new LinearLayout(this);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            rowLayout.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowParams.setMargins(0, dp(3), 0, dp(3));
            rowLayout.setLayoutParams(rowParams);

            for (String key : row) {
                View keyView = createKey(key);
                rowLayout.addView(keyView);
            }
            keyboardLayout.addView(rowLayout);
        }

        // Space & utility row
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bottomParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bottomParams.setMargins(0, dp(3), 0, dp(3));
        bottomRow.setLayoutParams(bottomParams);

        Button clearBtn = createUtilityButton("Clear", 0xffef4444, v -> notepad.setText(""));
        Button spaceBtn = createUtilityButton("Space", 0xff334155, v -> insertText(" "));
        Button dotBtn = createUtilityButton(".", 0xff334155, v -> insertText("."));

        LinearLayout.LayoutParams lpUtil = new LinearLayout.LayoutParams(0, dp(46), 1.0f);
        lpUtil.setMargins(dp(3), 0, dp(3), 0);
        clearBtn.setLayoutParams(lpUtil);
        dotBtn.setLayoutParams(lpUtil);

        LinearLayout.LayoutParams lpSpace = new LinearLayout.LayoutParams(0, dp(46), 2.0f);
        lpSpace.setMargins(dp(3), 0, dp(3), 0);
        spaceBtn.setLayoutParams(lpSpace);

        bottomRow.addView(clearBtn);
        bottomRow.addView(spaceBtn);
        bottomRow.addView(dotBtn);

        keyboardLayout.addView(bottomRow);
    }

    private View createKey(String label) {
        Button btn = new Button(this);
        String displayLabel = label;
        if (label.length() == 1 && !label.equals("↑") && !label.equals("⌫")) {
            displayLabel = isUppercase ? label.toUpperCase() : label.toLowerCase();
        }
        btn.setText(displayLabel);
        btn.setTextSize(16);
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setPadding(0, 0, 0, 0);

        int btnColor = 0xff1e293b; // standard key color slate 800
        if (label.equals("↑") || label.equals("⌫")) {
            btnColor = 0xff475569; // slate 600 for modifier keys
        }
        btn.setBackground(rounded(btnColor, dp(6)));

        final String finalLabel = displayLabel;
        btn.setOnClickListener(v -> {
            if (label.equals("↑")) {
                isUppercase = !isUppercase;
                buildKeyboard();
            } else if (label.equals("⌫")) {
                deleteLastChar();
            } else {
                insertText(finalLabel);
            }
        });

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(46), 1.0f);
        params.setMargins(dp(3), 0, dp(3), 0);
        btn.setLayoutParams(params);

        return btn;
    }

    private Button createUtilityButton(String text, int color, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(14);
        btn.setTextColor(Color.WHITE);
        btn.setAllCaps(false);
        btn.setBackground(rounded(color, dp(8)));
        btn.setOnClickListener(listener);
        return btn;
    }

    private void insertText(String text) {
        int start = Math.max(notepad.getSelectionStart(), 0);
        int end = Math.max(notepad.getSelectionEnd(), 0);
        notepad.getText().replace(Math.min(start, end), Math.max(start, end), text, 0, text.length());
    }

    private void deleteLastChar() {
        int start = notepad.getSelectionStart();
        int end = notepad.getSelectionEnd();
        if (start != end) {
            notepad.getText().delete(Math.min(start, end), Math.max(start, end));
        } else if (start > 0) {
            notepad.getText().delete(start - 1, start);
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
