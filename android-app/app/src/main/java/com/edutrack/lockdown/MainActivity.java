package com.edutrack.lockdown;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private DevicePolicyController policy;
    private EditText codeInput;
    private EditText newCodeInput;
    private EditText apiBaseInput;
    private EditText apiKeyInput;
    private EditText studentInput;
    private EditText pairingCodeInput;
    private EditText wallpaperUrlInput;
    private EditText subjectNameInput;
    private EditText marksInput;
    private EditText maxMarksInput;
    private CheckBox wifiAllowedInput;
    private CheckBox brightnessAllowedInput;
    private CheckBox mobileNetworkAllowedInput;
    private CheckBox callingAllowedInput;
    private TextView status;
    private TextView selectedAppsText;
    private int wizardStep = 1;
    private boolean showExperimentalSettings = false;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        policy = new DevicePolicyController(this);
        requestRuntimePermissions();
        startTelemetryService();
        if (AppConfig.isPaired(this) && !AppConfig.isOnboardingComplete(this)) {
            wizardStep = 3;
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (policy != null && AppConfig.lockdownEnabled(this)) {
            policy.reapplyLockdown(this);
            policy.blockSettingsApp();
        } else if (policy != null) {
            policy.exitLockdown(this);
        }
        if (AppConfig.isPaired(this)) {
            runNetworkQuietly(() -> ApiClient.syncAcademics(this));
            if (!AppConfig.isOnboardingComplete(this)) {
                wizardStep = 3;
            }
        }
        render();
    }

    @Override
    public void onBackPressed() {
        if (!AppConfig.lockdownEnabled(this)) {
            super.onBackPressed();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && AppConfig.lockdownEnabled(this)) {
            applyLockdownWindowMode(true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        startTelemetryService();
    }

    private void render() {
        if (AppConfig.lockdownEnabled(this)) {
            setContentView(buildStudentLauncher());
        } else if (AppConfig.isOnboardingComplete(this)) {
            setContentView(buildParentSettings());
        } else {
            setContentView(buildOnboardingWizard());
        }
        refreshStatus();
    }

    private View buildStudentLauncher() {
        applyLockdownWindowMode(true);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = rootLayout();
        Drawable wallpaper = WallpaperStore.load(this);
        if (wallpaper != null) {
            root.setBackground(wallpaper);
        } else {
            root.setBackground(gradient(0xff0f172a, 0xff1e1b4b, dp(0)));
        }
        scroll.addView(root);
        status = null;

        TextView title = text("EduTrack Lockdown", 24);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setShadowLayer(8, 0, 2, 0xaa000000);
        root.addView(title);

        TextView subtitle = text(AppConfig.isPaired(this) ? "Parent policy sync is active" : "Waiting for parent pairing", 13);
        subtitle.setTextColor(0xffe2e8f0);
        subtitle.setShadowLayer(6, 0, 2, 0xaa000000);
        root.addView(subtitle);

        root.addView(buildPredictionSection(true));

        List<AppEntry> allowedApps = selectedLaunchableApps();
        if (allowedApps.isEmpty()) {
            root.addView(infoCard("No apps allowed yet. Parent must add apps first."));
        } else {
            Map<String, Long> usage = usageByPackage();
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(3);
            grid.setPadding(0, dp(8), 0, dp(12));
            for (AppEntry app : allowedApps) {
                grid.addView(appLauncherTile(app, usage.getOrDefault(app.packageName, 0L)));
            }
            root.addView(grid);
        }

        // Built-in tools grid
        TextView toolsHeader = text("System Utilities", 18);
        toolsHeader.setTextColor(Color.WHITE);
        toolsHeader.setTypeface(Typeface.DEFAULT_BOLD);
        toolsHeader.setShadowLayer(6, 0, 2, 0xaa000000);
        root.addView(toolsHeader);

        GridLayout toolsGrid = new GridLayout(this);
        toolsGrid.setColumnCount(3);
        toolsGrid.setPadding(0, dp(8), 0, dp(12));

        List<ToolEntry> systemTools = new ArrayList<>();
        systemTools.add(new ToolEntry("ERP", android.R.drawable.ic_menu_info_details, view -> 
                startActivity(new Intent(this, ErpActivity.class))));
        systemTools.add(new ToolEntry("Camera", android.R.drawable.ic_menu_camera, view -> 
                startActivity(new Intent(this, CameraActivity.class))));
        systemTools.add(new ToolEntry("Keyboard", android.R.drawable.ic_menu_edit, view -> 
                startActivity(new Intent(this, KeyboardActivity.class))));
        systemTools.add(new ToolEntry("Gallery", android.R.drawable.ic_menu_gallery, view -> 
                startActivity(new Intent(this, GalleryActivity.class))));
        systemTools.add(new ToolEntry("Control", android.R.drawable.ic_menu_preferences, view -> 
                showControlPanelDialog()));

        for (ToolEntry tool : systemTools) {
            toolsGrid.addView(toolLauncherTile(tool));
        }
        root.addView(toolsGrid);

        if (AppConfig.isPaired(this)) {
            root.addView(button("Sync parent policy now", view -> syncParentPolicyNow(), false));
        }
        return scroll;
    }

    private View buildParentSettings() {
        applyLockdownWindowMode(false);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = rootLayout();
        scroll.addView(root);

        TextView title = text("EduTrack Parent Settings", 24);
        title.setTextColor(0xff0f172a);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        status = text("", 14);
        status.setTextColor(0xff475569);
        root.addView(status);

        codeInput = input("Parent code / exit code", ParentCodeStore.getCode(this));
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        root.addView(codeInput);
        newCodeInput = input("New parent code", "");
        newCodeInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        root.addView(newCodeInput);

        Button toggleExperimental = button(showExperimentalSettings ? "Hide Advanced/Debug Settings" : "Show Advanced/Debug Settings", view -> {
            showExperimentalSettings = !showExperimentalSettings;
            render();
        });
        root.addView(toggleExperimental);

        if (showExperimentalSettings) {
            LinearLayout experimentalLayout = new LinearLayout(this);
            experimentalLayout.setOrientation(LinearLayout.VERTICAL);
            experimentalLayout.setPadding(dp(12), dp(12), dp(12), dp(12));
            experimentalLayout.setBackground(rounded(0xfff1f5f9, dp(12)));
            LinearLayout.LayoutParams expParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            expParams.setMargins(0, dp(6), 0, dp(12));
            experimentalLayout.setLayoutParams(expParams);

            TextView expTitle = text("Advanced/Debug Settings", 14);
            expTitle.setTypeface(Typeface.DEFAULT_BOLD);
            expTitle.setTextColor(0xff475569);
            experimentalLayout.addView(expTitle);

            apiBaseInput = input("API base URL", AppConfig.apiBase(this));
            experimentalLayout.addView(apiBaseInput);
            apiKeyInput = input("API key", AppConfig.apiKey(this));
            experimentalLayout.addView(apiKeyInput);

            studentInput = input("Student ID", AppConfig.studentId(this));
            experimentalLayout.addView(studentInput);
            pairingCodeInput = input("Parent pairing code", "");
            pairingCodeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            experimentalLayout.addView(pairingCodeInput);

            experimentalLayout.addView(button("Pair with parent code", view -> {
                String pairingCode = pairingCodeInput.getText().toString().trim();
                if (pairingCode.isEmpty()) {
                    setStatus("Enter the fresh pairing code from the parent portal.");
                    Toast.makeText(this, "Enter pairing code", Toast.LENGTH_LONG).show();
                    return;
                }
                AppConfig.save(this, apiBaseInput.getText().toString(), apiKeyInput.getText().toString(),
                        studentInput.getText().toString(), AppConfig.allowedApps(this));
                setStatus("Pairing phone with parent portal...");
                runNetwork(() -> {
                    String student = ApiClient.claimPairingCode(this, pairingCode);
                    runOnUiThread(() -> {
                        studentInput.setText(AppConfig.studentId(this));
                        pairingCodeInput.setText("");
                        Toast.makeText(this, "Phone paired with parent portal", Toast.LENGTH_LONG).show();
                        if (!hasUsageAccess()) {
                            Toast.makeText(this, "Enable Usage Access so app time can be sent.", Toast.LENGTH_LONG).show();
                            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                        }
                        new AlertDialog.Builder(this)
                                .setTitle("Phone paired")
                                .setMessage("Connected to parent portal for " + student + ".")
                                .setPositiveButton("OK", null)
                                .show();
                    });
                    applySyncedPolicy();
                    WallpaperStore.ensureDownloaded(this);
                    startTelemetryService();
                    ApiClient.postTelemetry(this, TelemetryCollector.collect(this));
                }, "Phone paired with parent portal.");
            }));

            experimentalLayout.addView(button("Test backend connection", view -> {
                AppConfig.save(this, apiBaseInput.getText().toString(), apiKeyInput.getText().toString(),
                        studentInput == null ? AppConfig.studentId(this) : studentInput.getText().toString(),
                        AppConfig.allowedApps(this));
                setStatus("Testing backend connection...");
                runNetwork(() -> ApiClient.testBackend(this), "Backend connection OK.");
            }));

            if (AppConfig.isPaired(this)) {
                experimentalLayout.addView(button("Sync parent policy now", view -> syncParentPolicyNow()));
            }

            root.addView(experimentalLayout);
        } else {
            apiBaseInput = new EditText(this);
            apiBaseInput.setText(AppConfig.apiBase(this));
            apiKeyInput = new EditText(this);
            apiKeyInput.setText(AppConfig.apiKey(this));
            studentInput = new EditText(this);
            studentInput.setText(AppConfig.studentId(this));
            pairingCodeInput = new EditText(this);
        }

        selectedAppsText = text(selectedAppsSummary(), 15);
        selectedAppsText.setTextColor(0xff334155);
        root.addView(selectedAppsText);
        root.addView(button("Add allowed apps", view -> runWithOnlineCode(codeInput.getText().toString(), this::showAppPicker)));

        root.addView(buildPredictionSection(false));

        wallpaperUrlInput = input("Lockdown wallpaper image URL", AppConfig.lockdownWallpaperUrl(this));
        root.addView(wallpaperUrlInput);
        root.addView(button("Save wallpaper", view -> runWithOnlineCode(codeInput.getText().toString(), () -> {
            AppConfig.setLockdownWallpaperUrl(this, wallpaperUrlInput.getText().toString());
            runNetwork(() -> {
                WallpaperStore.ensureDownloaded(this);
                if (AppConfig.isPaired(this)) ApiClient.putPolicy(this, AppConfig.lockdownEnabled(this));
            }, "Wallpaper saved.");
        })));

        wifiAllowedInput = new CheckBox(this);
        wifiAllowedInput.setText("Allow Wi-Fi control");
        wifiAllowedInput.setChecked(AppConfig.allowWifi(this));
        root.addView(wifiAllowedInput);

        brightnessAllowedInput = new CheckBox(this);
        brightnessAllowedInput.setText("Allow brightness control");
        brightnessAllowedInput.setChecked(AppConfig.allowBrightness(this));
        root.addView(brightnessAllowedInput);

        mobileNetworkAllowedInput = new CheckBox(this);
        mobileNetworkAllowedInput.setText("Allow mobile network control");
        mobileNetworkAllowedInput.setChecked(AppConfig.allowMobileNetwork(this));
        root.addView(mobileNetworkAllowedInput);

        callingAllowedInput = new CheckBox(this);
        callingAllowedInput.setText("Allow calling");
        callingAllowedInput.setChecked(AppConfig.allowCalling(this));
        root.addView(callingAllowedInput);

        root.addView(button("Save parent settings", view -> runWithOnlineCode(codeInput.getText().toString(), () -> {
            saveParentSettings();
            if (AppConfig.isPaired(this)) {
                runNetwork(() -> {
                    ApiClient.registerDevice(this);
                    ApiClient.putPolicy(this, false);
                }, "Settings saved and synced.");
            } else {
                setStatus("Settings saved locally. Generate and enter a parent pairing code to sync.");
            }
        })));

        root.addView(button("Change parent code", view -> runWithOnlineCode(codeInput.getText().toString(), () -> {
            String newCode = newCodeInput.getText().toString().trim();
            if (newCode.length() < 3) {
                Toast.makeText(this, "Passcode must be at least 3 digits.", Toast.LENGTH_LONG).show();
                return;
            }
            if (AppConfig.isPaired(this)) {
                setStatus("Updating parent code in database...");
                runNetwork(() -> ApiClient.putPolicy(this, AppConfig.lockdownEnabled(this), newCode), "Parent code updated in database.");
            } else {
                setStatus("Cannot update online: phone is not paired.");
                Toast.makeText(this, "Phone is not paired.", Toast.LENGTH_LONG).show();
            }
            newCodeInput.setText("");
        })));

        root.addView(button("Enable device admin", view -> policy.requestBasicAdmin(this)));
        root.addView(button("Enable accessibility guard", view ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        root.addView(button("Set as default launcher", view -> policy.requestDefaultLauncher(this)));
        root.addView(button("Open usage access settings", view ->
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))));
        root.addView(button("Allow brightness write settings", view ->
                startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + getPackageName())))));

        root.addView(button("Preview Wi-Fi", view -> policy.openWifiSettings(this)));
        root.addView(button("Preview mobile network", view -> policy.openMobileNetworkSettings(this)));
        root.addView(button("Preview calling", view -> policy.openDialer(this)));
        root.addView(button("Preview brightness", view -> policy.openBrightnessSettings(this)));

        root.addView(button("Enter lockdown", view -> runWithOnlineCode(codeInput.getText().toString(), () -> {
            saveParentSettings();
            if (!policy.isDeviceOwner() && !policy.isDefaultLauncher()) {
                AppConfig.setLockdownEnabled(this, true);
                Toast.makeText(this, "Select EduTrack Lockdown as Home app first.", Toast.LENGTH_LONG).show();
                policy.requestDefaultLauncher(this);
                return;
            }
            policy.enterLockdown(this, AppConfig.allowedApps(this));
            if (AppConfig.isPaired(this)) {
                runNetwork(() -> ApiClient.putPolicy(this, true), "Lockdown enabled.");
            } else {
                setStatus("Lockdown enabled locally. Pair with parent portal to sync.");
            }
            render();
        })));

        return scroll;
    }

    private View buildPredictionSection(boolean studentMode) {
        List<SubjectMark> subjects = academicSubjects();
        AcademicSnapshot snapshot = AcademicSnapshot.from(this, subjects);

        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(dp(16), dp(16), dp(16), dp(16));
        section.setBackground(studentMode ? glassCard(dp(18)) : rounded(0xffffffff, dp(16)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, dp(12), 0, dp(12));
        section.setLayoutParams(params);

        TextView title = text("Academic prediction", 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(studentMode ? Color.WHITE : 0xff0f172a);
        section.addView(title);

        TextView summary = text(snapshot.summary(), 14);
        summary.setTextColor(studentMode ? 0xffcbd5e1 : 0xff475569);
        section.addView(summary);

        AcademicChartView chart = new AcademicChartView(this);
        chart.setSubjects(subjects, snapshot.averagePercent, snapshot.predictedPercent);
        section.addView(chart, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(subjects.isEmpty() ? 150 : Math.min(290, 130 + subjects.size() * 38))
        ));

        if (subjects.isEmpty()) {
            TextView empty = text("No prediction available yet.", 14);
            empty.setTextColor(studentMode ? 0xffcbd5e1 : 0xff64748b);
            section.addView(empty);
        } else if (studentMode) {
            section.addView(insightCard("Student", snapshot.studentInsight, 0xffe0f2fe, 0xff075985));
        } else {
            section.addView(insightCard("Parent", snapshot.parentInsight, 0xffdcfce7, 0xff166534));
            section.addView(insightCard("Teacher", snapshot.teacherInsight, 0xfffff7ed, 0xff9a3412));
            section.addView(insightCard("Student", snapshot.studentInsight, 0xffe0f2fe, 0xff075985));
        }

        if (!studentMode) {
            if (AppConfig.isPaired(this)) {
                section.addView(button("Sync academic prediction", view -> {
                    setStatus("Syncing academic marks...");
                    runNetwork(() -> ApiClient.syncAcademics(this), "Academic prediction synced.");
                }));
            }
        }
        return section;
    }

    private View insightCard(String label, String value, int backgroundColor, int textColor) {
        TextView card = text(label + "\n" + value, 14);
        card.setTextColor(textColor);
        card.setTypeface(Typeface.DEFAULT_BOLD);
        card.setBackground(rounded(backgroundColor, dp(12)));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, dp(6), 0, dp(6));
        card.setLayoutParams(params);
        return card;
    }

    private void saveSubjectMarks() throws Exception {
        String subject = subjectNameInput.getText().toString().trim();
        double score = Double.parseDouble(marksInput.getText().toString().trim());
        double maxScore = Double.parseDouble(maxMarksInput.getText().toString().trim());
        if (subject.isEmpty()) throw new IllegalArgumentException("Enter subject name.");
        if (maxScore <= 0 || score < 0 || score > maxScore) {
            throw new IllegalArgumentException("Enter valid marks and maximum marks.");
        }
        addLocalSubjectMark(subject, score, maxScore);
        subjectNameInput.setText("");
        marksInput.setText("");
        maxMarksInput.setText("100");
        setStatus("Subject marks saved locally.");
        if (AppConfig.isPaired(this)) {
            runNetwork(() -> ApiClient.postSubjectMark(this, subject, score, maxScore), "Subject marks uploaded.");
        }
        render();
    }

    private void addLocalSubjectMark(String subject, double score, double maxScore) throws Exception {
        JSONArray existing = new JSONArray(AppConfig.academicMarks(this));
        JSONArray updated = new JSONArray();
        for (int i = 0; i < existing.length(); i += 1) {
            JSONObject item = existing.optJSONObject(i);
            if (item == null) continue;
            if (subject.equalsIgnoreCase(item.optString("subjectName", item.optString("subject", "")))) continue;
            updated.put(item);
        }
        JSONObject mark = new JSONObject();
        mark.put("subjectName", subject);
        mark.put("score", score);
        mark.put("maxScore", maxScore);
        mark.put("percent", Math.round((score / maxScore) * 1000.0) / 10.0);
        updated.put(mark);
        AppConfig.setAcademicMarks(this, updated.toString());
    }

    private List<SubjectMark> academicSubjects() {
        List<SubjectMark> subjects = new ArrayList<>();
        try {
            JSONArray marks = new JSONArray(AppConfig.academicMarks(this));
            for (int i = 0; i < marks.length(); i += 1) {
                JSONObject item = marks.optJSONObject(i);
                if (item == null) continue;
                String name = item.optString("subjectName", item.optString("subject", "")).trim();
                double score = item.optDouble("score", item.optDouble("marks", 0));
                double maxScore = item.optDouble("maxScore", item.optDouble("maxMarks", 100));
                double percent = item.has("percent") ? item.optDouble("percent", 0) : (score / maxScore) * 100.0;
                if (!name.isEmpty() && maxScore > 0) subjects.add(new SubjectMark(name, score, maxScore, percent));
            }
        } catch (Exception ignored) {
            AppConfig.setAcademicMarks(this, "[]");
        }
        subjects.sort(Comparator.comparing(subject -> subject.name.toLowerCase()));
        return subjects;
    }

    private void showAppPicker() {
        List<AppEntry> apps = allLaunchableApps();
        Set<String> selected = DevicePolicyController.parsePackages(AppConfig.allowedApps(this));
        String[] labels = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];

        for (int i = 0; i < apps.size(); i += 1) {
            AppEntry app = apps.get(i);
            labels[i] = app.label;
            checked[i] = selected.contains(app.packageName);
        }

        new AlertDialog.Builder(this)
                .setTitle("Allowed apps")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    AppEntry app = apps.get(which);
                    if (isChecked) {
                        selected.add(app.packageName);
                    } else {
                        selected.remove(app.packageName);
                    }
                })
                .setPositiveButton("Save", (dialog, which) -> {
                    AppConfig.setAllowedApps(this, joinPackages(selected));
                    if (selectedAppsText != null) selectedAppsText.setText(selectedAppsSummary());
                    if (AppConfig.isPaired(this)) {
                        setStatus("Saving allowed apps to parent policy...");
                        runNetwork(() -> ApiClient.putPolicy(this, AppConfig.lockdownEnabled(this)), "Allowed apps saved.");
                    } else {
                        setStatus("Allowed apps saved locally. Pair with parent portal to keep them synced.");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showExitDialog() {
        EditText input = input("Parent code", "");
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle("Exit lockdown")
                .setView(input)
                .setPositiveButton("Exit", (dialog, which) -> {
                    runWithOnlineCode(input.getText().toString(), () -> {
                        policy.exitLockdown(this);
                        if (AppConfig.isPaired(this)) {
                            runNetwork(() -> ApiClient.putPolicy(this, false), "Lockdown disabled.");
                        }
                        render();
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openAllowedApp(String packageName) {
        AppConfig.incrementLaunchCount(this, packageName);
        policy.ensurePackageCanLaunch(packageName);
        Intent intent = launcherIntentForPackage(packageName);
        if (intent == null) {
            Toast.makeText(this, "App cannot be opened", Toast.LENGTH_SHORT).show();
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            startActivity(intent);
        } catch (RuntimeException error) {
            Toast.makeText(this, "Open failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void saveParentSettings() {
        AppConfig.save(this, apiBaseInput.getText().toString(), apiKeyInput.getText().toString(),
                studentInput.getText().toString(), AppConfig.allowedApps(this));
        if (wallpaperUrlInput != null) {
            AppConfig.setLockdownWallpaperUrl(this, wallpaperUrlInput.getText().toString());
        }
        AppConfig.setAllowedSettings(
                this,
                wifiAllowedInput.isChecked(),
                brightnessAllowedInput.isChecked(),
                mobileNetworkAllowedInput.isChecked(),
                callingAllowedInput.isChecked()
        );
    }

    private void syncParentPolicyNow() {
        if (!AppConfig.isPaired(this)) {
            setStatus("Pair this phone with the parent portal first.");
            Toast.makeText(this, "Pair this phone first", Toast.LENGTH_LONG).show();
            return;
        }
        setStatus("Syncing parent policy...");
        runNetwork(this::applySyncedPolicy, "Parent policy synced.");
    }

    private void applySyncedPolicy() throws Exception {
        boolean enabled = ApiClient.syncPolicy(this);
        try {
            ApiClient.syncAcademics(this);
        } catch (Exception ignored) {}
        WallpaperStore.ensureDownloaded(this);
        runOnUiThread(() -> {
            if (enabled) {
                if (!policy.isDeviceOwner() && !policy.isDefaultLauncher()) {
                    Toast.makeText(this, "Select EduTrack Lockdown as Home app.", Toast.LENGTH_LONG).show();
                    policy.requestDefaultLauncher(this);
                }
                policy.enterLockdown(this, AppConfig.allowedApps(this));
                policy.blockSettingsApp();
            } else {
                policy.exitLockdown(this);
            }
            render();
        });
    }

    private List<AppEntry> selectedLaunchableApps() {
        Set<String> selected = DevicePolicyController.parsePackages(AppConfig.allowedApps(this));
        selected.addAll(policy.defaultLauncherPackages());
        List<AppEntry> apps = new ArrayList<>();
        for (AppEntry app : allLaunchableApps()) {
            if (selected.contains(app.packageName)) apps.add(app);
        }
        return apps;
    }

    private List<AppEntry> allLaunchableApps() {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = getPackageManager().queryIntentActivities(intent, 0);
        List<AppEntry> apps = new ArrayList<>();
        for (ResolveInfo info : resolved) {
            String packageName = info.activityInfo.packageName;
            if (packageName.equals(getPackageName())) continue;
            CharSequence label = info.loadLabel(getPackageManager());
            Drawable icon = info.loadIcon(getPackageManager());
            apps.add(new AppEntry(label == null ? packageName : label.toString(), packageName, icon));
        }
        apps.sort(Comparator.comparing(app -> app.label.toLowerCase()));
        return apps;
    }

    private Intent launcherIntentForPackage(String packageName) {
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        query.setPackage(packageName);
        List<ResolveInfo> matches = getPackageManager().queryIntentActivities(query, 0);
        if (matches.isEmpty()) return getPackageManager().getLaunchIntentForPackage(packageName);
        ResolveInfo match = matches.get(0);
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setComponent(new ComponentName(match.activityInfo.packageName, match.activityInfo.name));
        return intent;
    }

    private View appLauncherTile(AppEntry app, long usageMs) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(6), dp(8), dp(6), dp(8));
        tile.setClickable(true);
        tile.setBackground(glassCard(dp(18)));
        tile.setOnClickListener(view -> openAllowedApp(app.packageName));

        GridLayout.LayoutParams tileParams = new GridLayout.LayoutParams();
        tileParams.width = getResources().getDisplayMetrics().widthPixels / 3 - dp(16);
        tileParams.height = GridLayout.LayoutParams.WRAP_CONTENT;
        tileParams.setMargins(dp(4), dp(4), dp(4), dp(10));
        tile.setLayoutParams(tileParams);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.icon);
        icon.setClickable(false);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(58), dp(58));
        tile.addView(icon, iconParams);

        TextView title = new TextView(this);
        title.setText(app.label);
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setClickable(false);
        tile.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(formatDuration(usageMs) + " • " + AppConfig.getLaunchCount(this, app.packageName) + " opens");
        subtitle.setTextSize(11);
        subtitle.setTextColor(0xffcbd5e1);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setClickable(false);
        tile.addView(subtitle);

        return tile;
    }

    private Map<String, Long> usageByPackage() {
        Map<String, Long> usage = new HashMap<>();
        UsageStatsManager manager = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        if (manager == null) return usage;

        long end = System.currentTimeMillis();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long start = cal.getTimeInMillis();
        List<UsageStats> stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end);
        if (stats == null) return usage;

        for (UsageStats stat : stats) {
            long time = stat.getTotalTimeInForeground();
            if (time <= 0) continue;
            String packageName = stat.getPackageName();
            usage.put(packageName, usage.getOrDefault(packageName, 0L) + time);
        }
        return usage;
    }

    private String formatDuration(long millis) {
        long minutes = millis / 60000L;
        if (minutes <= 0) return "0 min";
        long hours = minutes / 60L;
        long remainingMinutes = minutes % 60L;
        if (hours <= 0) return remainingMinutes + " min";
        if (remainingMinutes == 0) return hours + " hr";
        return hours + " hr " + remainingMinutes + " min";
    }

    private String selectedAppsSummary() {
        List<AppEntry> apps = selectedLaunchableApps();
        if (apps.isEmpty()) return "Allowed apps: none";
        StringBuilder value = new StringBuilder("Allowed apps:");
        for (AppEntry app : apps) {
            value.append("\n").append(app.label);
        }
        return value.toString();
    }

    private String joinPackages(Set<String> packages) {
        StringBuilder value = new StringBuilder();
        for (String packageName : new LinkedHashSet<>(packages)) {
            if (value.length() > 0) value.append(",");
            value.append(packageName);
        }
        return value.toString();
    }

    private void runWithOnlineCode(String enteredCode, Runnable onSuccess) {
        if (enteredCode == null || enteredCode.trim().isEmpty()) {
            setStatus("Please enter parent code.");
            Toast.makeText(this, "Enter parent code", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AppConfig.isPaired(this)) {
            if (ParentCodeStore.DEFAULT_CODE.equals(enteredCode.trim())) {
                try {
                    onSuccess.run();
                    refreshStatus();
                } catch (Exception error) {
                    setStatus(error.getMessage());
                }
            } else {
                setStatus("Incorrect parent code. Phone is not paired, use default code 999.");
                Toast.makeText(this, "Phone is not paired. Use default code 999.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        AlertDialog progress = new AlertDialog.Builder(this)
                .setTitle("Verifying")
                .setMessage("Verifying parent code online...")
                .setCancelable(false)
                .create();
        progress.show();

        new Thread(() -> {
            boolean success = ApiClient.verifyExitCodeOnline(this, enteredCode);
            runOnUiThread(() -> {
                progress.dismiss();
                if (success) {
                    try {
                        onSuccess.run();
                        refreshStatus();
                    } catch (Exception error) {
                        setStatus(error.getMessage());
                    }
                } else {
                    setStatus("Incorrect parent code or connection error. Internet is required.");
                    Toast.makeText(this, "Incorrect parent code or connection error. Internet is required.", Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void runNetwork(NetworkAction action, String success) {
        new Thread(() -> {
            try {
                action.run();
                runOnUiThread(() -> {
                    setStatus(success);
                    Toast.makeText(this, success, Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    String message = "API error: " + error.getMessage();
                    setStatus(message);
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void runNetworkQuietly(NetworkAction action) {
        new Thread(() -> {
            try {
                action.run();
                runOnUiThread(this::render);
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void requestRuntimePermissions() {
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.CAMERA,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS
        }, 20);
    }

    private void startTelemetryService() {
        try {
            startForegroundService(new Intent(this, TelemetryService.class));
        } catch (RuntimeException error) {
            setStatus("Telemetry service needs location/notification permission before it can start.");
        }
    }

    private void refreshStatus() {
        setStatus("Device owner: " + policy.isDeviceOwner()
                + "\nDefault launcher: " + policy.isDefaultLauncher()
                + "\nQuick settings blocked: " + policy.canBlockQuickSettings()
                + "\nLockdown: " + AppConfig.lockdownEnabled(this)
                + "\nPaired with parent: " + AppConfig.isPaired(this)
                + "\nUsage access: " + hasUsageAccess()
                + "\nLocation permission: " + hasLocationPermission()
                + "\nSMS permission: " + hasSmsPermission()
                + "\nDevice ID: " + AppConfig.deviceId(this)
                + (policy.canBlockQuickSettings() ? "" : "\nQuick settings require Device Owner setup."));
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasSmsPermission() {
        return checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasUsageAccess() {
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (appOps == null) return false;
        int mode = appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                getPackageName()
        );
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void applyLockdownWindowMode(boolean enabled) {
        Window window = getWindow();
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            );
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    private LinearLayout rootLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xfff8fafc);
        return root;
    }

    private TextView text(String value, int sp) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sp);
        text.setPadding(0, dp(8), 0, dp(8));
        text.setTextColor(0xff1e293b);
        return text;
    }

    private EditText input(String hint, String value) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(value);
        input.setSingleLine(false);
        input.setPadding(0, dp(8), 0, dp(8));
        input.setTextColor(0xff0f172a);
        input.setHintTextColor(0xff94a3b8);
        input.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffcbd5e1));
        return input;
    }

    private Button button(String label, View.OnClickListener listener) {
        return button(label, listener, false);
    }

    private Button button(String label, View.OnClickListener listener, boolean danger) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setBackground(rounded(danger ? 0xffef4444 : 0xff0f172a, dp(14)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(50)
        );
        params.setMargins(0, dp(6), 0, dp(8));
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private View infoCard(String message) {
        TextView card = text(message, 15);
        card.setTextColor(0xff0f172a);
        card.setBackground(rounded(0xeeffffff, dp(18)));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, dp(10), 0, dp(12));
        card.setLayoutParams(params);
        return card;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private GradientDrawable gradient(int topColor, int bottomColor, int radius) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topColor, bottomColor}
        );
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private void setStatus(String value) {
        if (status != null) status.setText(value);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private interface Action {
        void run() throws Exception;
    }

    private interface NetworkAction {
        void run() throws Exception;
    }

    private static final class SubjectMark {
        final String name;
        final double score;
        final double maxScore;
        final double percent;

        SubjectMark(String name, double score, double maxScore, double percent) {
            this.name = name;
            this.score = score;
            this.maxScore = maxScore;
            this.percent = Math.max(0, Math.min(100, percent));
        }
    }

    private static final class AcademicSnapshot {
        final double averagePercent;
        final double predictedPercent;
        final String parentInsight;
        final String teacherInsight;
        final String studentInsight;

        private AcademicSnapshot(
                double averagePercent,
                double predictedPercent,
                String parentInsight,
                String teacherInsight,
                String studentInsight
        ) {
            this.averagePercent = averagePercent;
            this.predictedPercent = predictedPercent;
            this.parentInsight = parentInsight;
            this.teacherInsight = teacherInsight;
            this.studentInsight = studentInsight;
        }

        static AcademicSnapshot from(Context context, List<SubjectMark> subjects) {
            double average = 0;
            double predicted = 0;
            String parentInsight = "Upload marks by subject to see parent guidance.";
            String teacherInsight = "Upload marks to identify class intervention areas.";
            String studentInsight = "Add marks to unlock your next study target.";

            if (!subjects.isEmpty()) {
                double total = 0;
                SubjectMark focus = subjects.get(0);
                SubjectMark strongest = subjects.get(0);
                for (SubjectMark subject : subjects) {
                    total += subject.percent;
                    if (subject.percent < focus.percent) focus = subject;
                    if (subject.percent > strongest.percent) strongest = subject;
                }
                average = Math.round((total / subjects.size()) * 10.0) / 10.0;
                predicted = Math.min(100, Math.round((average + 4.0) * 10.0) / 10.0);
                parentInsight = "Focus support on " + focus.name + " and keep " + strongest.name + " consistent.";
                teacherInsight = "Plan revision checks for " + focus.name + " and group practice by score band.";
                studentInsight = "Next target: improve " + focus.name + " by 5%.";
            }

            try {
                String cachedPrediction = AppConfig.academicPrediction(context);
                if (cachedPrediction != null && !cachedPrediction.isEmpty() && !cachedPrediction.equals("{}")) {
                    org.json.JSONObject obj = new org.json.JSONObject(cachedPrediction);
                    if (obj.has("averagePercent")) average = obj.optDouble("averagePercent", average);
                    if (obj.has("predictedPercent")) predicted = obj.optDouble("predictedPercent", predicted);
                    if (obj.has("parentInsight")) parentInsight = obj.optString("parentInsight", parentInsight);
                    if (obj.has("teacherInsight")) teacherInsight = obj.optString("teacherInsight", teacherInsight);
                    if (obj.has("studentInsight")) studentInsight = obj.optString("studentInsight", studentInsight);
                }
            } catch (Exception ignored) {
            }

            return new AcademicSnapshot(
                    average,
                    predicted,
                    parentInsight,
                    teacherInsight,
                    studentInsight
            );
        }

        String summary() {
            if (averagePercent <= 0) return "No academic marks uploaded yet.";
            String band = predictedPercent >= 85 ? "Excellent" : predictedPercent >= 70 ? "On track" : "Needs focus";
            return "Average " + averagePercent + "%  |  Predicted " + predictedPercent + "%  |  " + band;
        }
    }

    private final class AcademicChartView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private List<SubjectMark> subjects = new ArrayList<>();
        private double average;
        private double predicted;

        AcademicChartView(Context context) {
            super(context);
            setPadding(dp(4), dp(10), dp(4), dp(10));
        }

        void setSubjects(List<SubjectMark> subjects, double average, double predicted) {
            this.subjects = subjects;
            this.average = average;
            this.predicted = predicted;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            boolean dark = AppConfig.lockdownEnabled(getContext());
            int width = getWidth();
            int top = dp(14);
            int ringSize = dp(86);
            int ringLeft = width - ringSize - dp(8);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(10));
            paint.setColor(dark ? 0x22ffffff : 0xffe2e8f0);
            oval.set(ringLeft, top, ringLeft + ringSize, top + ringSize);
            canvas.drawArc(oval, -90, 360, false, paint);
            paint.setColor(predicted >= 70 ? 0xff10b981 : 0xfff97316);
            canvas.drawArc(oval, -90, (float) (360 * predicted / 100.0), false, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(18));
            paint.setColor(dark ? Color.WHITE : 0xff0f172a);
            canvas.drawText(Math.round(predicted) + "%", ringLeft + ringSize / 2f, top + dp(48), paint);
            paint.setTextSize(dp(10));
            paint.setColor(dark ? 0xffcbd5e1 : 0xff64748b);
            canvas.drawText("prediction", ringLeft + ringSize / 2f, top + dp(64), paint);

            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(12));
            paint.setColor(dark ? Color.WHITE : 0xff334155);
            canvas.drawText("Subject performance", dp(4), top + dp(4), paint);

            if (subjects.isEmpty()) {
                paint.setTypeface(Typeface.DEFAULT);
                paint.setTextSize(dp(13));
                paint.setColor(dark ? 0xffcbd5e1 : 0xff64748b);
                canvas.drawText("No marks available", dp(4), top + dp(46), paint);
                return;
            }

            int chartTop = top + dp(28);
            int chartRight = ringLeft - dp(14);
            int barWidth = Math.max(dp(80), chartRight - dp(110));
            for (int i = 0; i < subjects.size(); i += 1) {
                SubjectMark subject = subjects.get(i);
                int y = chartTop + i * dp(36);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(dp(11));
                paint.setColor(dark ? Color.WHITE : 0xff0f172a);
                canvas.drawText(trimLabel(subject.name), dp(4), y + dp(12), paint);

                int barLeft = dp(104);
                int barTop = y;
                paint.setColor(dark ? 0x22ffffff : 0xffe2e8f0);
                canvas.drawRoundRect(barLeft, barTop, barLeft + barWidth, barTop + dp(14), dp(7), dp(7), paint);
                paint.setColor(subject.percent >= average ? 0xff2563eb : 0xfff59e0b);
                canvas.drawRoundRect(
                        barLeft,
                        barTop,
                        barLeft + (float) (barWidth * subject.percent / 100.0),
                        barTop + dp(14),
                        dp(7),
                        dp(7),
                        paint
                );
                paint.setTextSize(dp(10));
                paint.setColor(dark ? 0xffcbd5e1 : 0xff475569);
                canvas.drawText(Math.round(subject.percent) + "%", barLeft + barWidth + dp(8), y + dp(12), paint);
            }
        }

        private String trimLabel(String label) {
            if (label.length() <= 12) return label;
            return label.substring(0, 11) + ".";
        }
    }

    private GradientDrawable glassCard(int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(0x22ffffff);
        drawable.setCornerRadius(radius);
        drawable.setStroke(dp(1), 0x33ffffff);
        return drawable;
    }

    private static class ToolEntry {
        final String label;
        final int iconRes;
        final View.OnClickListener clickListener;

        ToolEntry(String label, int iconRes, View.OnClickListener clickListener) {
            this.label = label;
            this.iconRes = iconRes;
            this.clickListener = clickListener;
        }
    }

    private View toolLauncherTile(ToolEntry tool) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(6), dp(8), dp(6), dp(8));
        tile.setClickable(true);
        tile.setBackground(glassCard(dp(18)));
        tile.setOnClickListener(tool.clickListener);

        GridLayout.LayoutParams tileParams = new GridLayout.LayoutParams();
        tileParams.width = getResources().getDisplayMetrics().widthPixels / 3 - dp(16);
        tileParams.height = GridLayout.LayoutParams.WRAP_CONTENT;
        tileParams.setMargins(dp(4), dp(4), dp(4), dp(10));
        tile.setLayoutParams(tileParams);

        ImageView icon = new ImageView(this);
        try {
            Drawable d = getResources().getDrawable(tool.iconRes);
            d.setTint(Color.WHITE);
            icon.setImageDrawable(d);
        } catch (Exception ignored) {}
        icon.setClickable(false);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(42), dp(42));
        iconParams.setMargins(0, dp(8), 0, dp(8));
        tile.addView(icon, iconParams);

        TextView title = new TextView(this);
        title.setText(tool.label);
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(1);
        title.setClickable(false);
        tile.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("System Tool");
        subtitle.setTextSize(11);
        subtitle.setTextColor(0xffcbd5e1);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setClickable(false);
        tile.addView(subtitle);

        return tile;
    }

    private void showControlPanelDialog() {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(20), dp(20), dp(20), dp(20));
        layout.setBackgroundColor(0xff0f172a);
        
        TextView title = new TextView(this);
        title.setText("EduTrack Control Panel");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setPadding(0, 0, 0, dp(16));
        title.setGravity(Gravity.CENTER);
        layout.addView(title);
        
        layout.addView(dialogButton("Wi-Fi Settings", view -> policy.openWifiSettings(this)));
        layout.addView(dialogButton("Mobile Network Settings", view -> policy.openMobileNetworkSettings(this)));
        layout.addView(dialogButton("Brightness Settings", view -> policy.openBrightnessSettings(this)));
        layout.addView(dialogButton("Built-in Dialer", view -> startActivity(new Intent(this, DialerActivity.class))));
        layout.addView(dialogButton("Parent Exit Settings", view -> showExitDialog()));
        
        builder.setView(layout);
        android.app.AlertDialog dialog = builder.create();
        dialog.show();
    }

    private Button dialogButton(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setBackground(rounded(0xff1e293b, dp(10)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
        );
        params.setMargins(0, dp(6), 0, dp(6));
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private boolean isAccessibilityServiceEnabled() {
        int accessibilityEnabled = 0;
        final String service = getPackageName() + "/" + LockdownAccessibilityService.class.getName();
        try {
            accessibilityEnabled = Settings.Secure.getInt(
                    getContentResolver(),
                    android.provider.Settings.Secure.ACCESSIBILITY_ENABLED
            );
        } catch (Settings.SettingNotFoundException ignored) {
        }
        android.text.TextUtils.SimpleStringSplitter mStringColonSplitter = new android.text.TextUtils.SimpleStringSplitter(':');
        if (accessibilityEnabled == 1) {
            String settingValue = Settings.Secure.getString(
                    getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (settingValue != null) {
                mStringColonSplitter.setString(settingValue);
                while (mStringColonSplitter.hasNext()) {
                    String accessibilityService = mStringColonSplitter.next();
                    if (accessibilityService.equalsIgnoreCase(service)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private View buildPermissionRow(String title, String desc, boolean isGranted, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackground(rounded(isGranted ? 0xfff0fdf4 : 0xfffef2f2, dp(12)));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rowParams.setMargins(0, dp(6), 0, dp(6));
        row.setLayoutParams(rowParams);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(this);
        label.setText(title);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextSize(15);
        label.setTextColor(isGranted ? 0xff166534 : 0xff991b1b);
        header.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView statusTextVal = new TextView(this);
        statusTextVal.setText(isGranted ? "✓ Active" : "✗ Pending");
        statusTextVal.setTypeface(Typeface.DEFAULT_BOLD);
        statusTextVal.setTextSize(13);
        statusTextVal.setTextColor(isGranted ? 0xff15803d : 0xffb91c1c);
        header.addView(statusTextVal);

        row.addView(header);

        TextView description = new TextView(this);
        description.setText(desc);
        description.setTextSize(12);
        description.setTextColor(isGranted ? 0xff1e7f49 : 0xffa04040);
        description.setPadding(0, dp(4), 0, dp(8));
        row.addView(description);

        if (!isGranted) {
            Button btn = new Button(this);
            btn.setText("Configure");
            btn.setAllCaps(false);
            btn.setTextColor(Color.WHITE);
            btn.setTextSize(13);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setBackground(rounded(0xffef4444, dp(8)));
            LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(36)
            );
            btn.setLayoutParams(btnParams);
            btn.setOnClickListener(listener);
            row.addView(btn);
        }

        return row;
    }

    private void saveParentSettingsForWizard() {
        AppConfig.save(this, apiBaseInput != null ? apiBaseInput.getText().toString() : AppConfig.apiBase(this),
                apiKeyInput != null ? apiKeyInput.getText().toString() : AppConfig.apiKey(this),
                AppConfig.studentId(this), AppConfig.allowedApps(this));
    }

    private View buildOnboardingWizard() {
        applyLockdownWindowMode(false);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = rootLayout();
        scroll.addView(root);

        TextView title = text("EduTrack Onboarding Wizard", 24);
        title.setTextColor(0xff0f172a);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView stepIndicator = text("Step " + wizardStep + " of 3", 16);
        stepIndicator.setTextColor(0xffef4444);
        stepIndicator.setTypeface(Typeface.DEFAULT_BOLD);
        stepIndicator.setPadding(0, 0, 0, dp(8));
        root.addView(stepIndicator);

        status = text("", 14);
        status.setTextColor(0xff475569);
        root.addView(status);

        if (wizardStep == 1) {
            TextView desc = text("Permissions are required so that EduTrack can secure your child's phone under lockdown.", 14);
            desc.setTextColor(0xff475569);
            root.addView(desc);

            boolean hasAccessibility = isAccessibilityServiceEnabled();
            boolean hasUsage = hasUsageAccess();
            boolean hasWriteSettings = Settings.System.canWrite(this);
            boolean hasSms = hasSmsPermission();
            
            ComponentName adminComponent = new ComponentName(this, EduTrackDeviceAdminReceiver.class);
            android.app.admin.DevicePolicyManager dpm = (android.app.admin.DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            boolean hasAdmin = dpm != null && dpm.isAdminActive(adminComponent);

            root.addView(buildPermissionRow("Accessibility Guard", "Required to prevent bypassing the lockdown.", hasAccessibility, view ->
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));

            root.addView(buildPermissionRow("Usage Access", "Required to track app time and counts.", hasUsage, view ->
                    startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))));

            root.addView(buildPermissionRow("Write Settings", "Required to control display brightness.", hasWriteSettings, view ->
                    startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())))));

            root.addView(buildPermissionRow("SMS Access", "Required to detect child's transaction payment SMS.", hasSms, view ->
                    requestRuntimePermissions()));

            root.addView(buildPermissionRow("Device Administrator", "Required to prevent unauthorized app uninstallation.", hasAdmin, view ->
                    policy.requestBasicAdmin(this)));

            root.addView(button("Next Step: Pairing & Passcode", view -> {
                if (!hasAccessibility || !hasUsage || !hasWriteSettings || !hasSmsPermission()) {
                    Toast.makeText(this, "Please configure all required permissions.", Toast.LENGTH_LONG).show();
                }
                wizardStep = 2;
                render();
            }));
        } else if (wizardStep == 2) {
            TextView desc = text("Enter the pairing code generated from the parent web portal to pair this device, and set a custom parent passcode.", 14);
            desc.setTextColor(0xff475569);
            root.addView(desc);

            apiBaseInput = input("API base URL", AppConfig.apiBase(this));
            root.addView(apiBaseInput);
            apiKeyInput = input("API key", AppConfig.apiKey(this));
            root.addView(apiKeyInput);

            pairingCodeInput = input("Parent pairing code", "");
            pairingCodeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            root.addView(pairingCodeInput);

            newCodeInput = input("New parent passcode (e.g. 1234)", "");
            newCodeInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            root.addView(newCodeInput);

            root.addView(button("Pair and Save Settings", view -> {
                String pairingCode = pairingCodeInput.getText().toString().trim();
                String newPasscode = newCodeInput.getText().toString().trim();
                if (pairingCode.isEmpty()) {
                    setStatus("Please enter a pairing code from the parent portal.");
                    Toast.makeText(this, "Enter pairing code", Toast.LENGTH_LONG).show();
                    return;
                }
                AppConfig.save(this, apiBaseInput.getText().toString(), apiKeyInput.getText().toString(),
                        AppConfig.studentId(this), AppConfig.allowedApps(this));
                setStatus("Pairing phone with parent portal...");
                runNetwork(() -> {
                    String studentName = ApiClient.claimPairingCode(this, pairingCode);
                    
                    if (!newPasscode.isEmpty()) {
                        if (newPasscode.length() >= 3) {
                            ApiClient.putPolicy(this, false, newPasscode);
                        } else {
                            throw new IllegalArgumentException("Passcode must be at least 3 digits.");
                        }
                    }

                    runOnUiThread(() -> {
                        Toast.makeText(this, "Paired successfully for " + studentName, Toast.LENGTH_LONG).show();
                        wizardStep = 3;
                        render();
                    });

                    applySyncedPolicy();
                    WallpaperStore.ensureDownloaded(this);
                    startTelemetryService();
                    ApiClient.postTelemetry(this, TelemetryCollector.collect(this));
                }, "Phone paired successfully.");
            }));

            root.addView(button("Back to Permissions", view -> {
                wizardStep = 1;
                render();
            }, true));
        } else if (wizardStep == 3) {
            TextView desc = text("Select the applications that your child is allowed to use during lockdown, then activate lockdown mode.", 14);
            desc.setTextColor(0xff475569);
            root.addView(desc);

            selectedAppsText = text(selectedAppsSummary(), 15);
            selectedAppsText.setTextColor(0xff334155);
            root.addView(selectedAppsText);

            root.addView(button("Configure Allowed Apps", view -> showAppPicker()));

            root.addView(button("Enter Lockdown Mode", view -> {
                saveParentSettingsForWizard();
                if (!policy.isDeviceOwner() && !policy.isDefaultLauncher()) {
                    AppConfig.setLockdownEnabled(this, true);
                    Toast.makeText(this, "Select EduTrack Lockdown as Home app first.", Toast.LENGTH_LONG).show();
                    policy.requestDefaultLauncher(this);
                    return;
                }
                AppConfig.setOnboardingComplete(this, true);
                policy.enterLockdown(this, AppConfig.allowedApps(this));
                if (AppConfig.isPaired(this)) {
                    runNetwork(() -> ApiClient.putPolicy(this, true), "Lockdown enabled.");
                }
                render();
            }));

            root.addView(button("Back to Pairing", view -> {
                wizardStep = 2;
                render();
            }, true));
        }

        return scroll;
    }

    private static final class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;

        AppEntry(String label, String packageName, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
        }
    }
}
