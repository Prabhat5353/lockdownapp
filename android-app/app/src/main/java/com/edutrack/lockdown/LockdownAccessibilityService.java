package com.edutrack.lockdown;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

public class LockdownAccessibilityService extends AccessibilityService {
    private static final String SETTINGS_PACKAGE = "com.android.settings";
    private static final String SYSTEM_UI_PACKAGE = "com.android.systemui";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!AppConfig.lockdownEnabled(this)) return;
        CharSequence packageNameValue = event.getPackageName();
        if (packageNameValue == null) return;

        String packageName = packageNameValue.toString();
        if (SETTINGS_PACKAGE.equals(packageName) && !AppConfig.settingsTemporarilyAllowed(this)) {
            blockAndReturnHome();
            return;
        }

        if (SYSTEM_UI_PACKAGE.equals(packageName) && isSystemPanelEvent(event)) {
            blockAndReturnHome();
        }

        if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            CharSequence pkgName = event.getPackageName();
            if (pkgName != null && pkgName.toString().toLowerCase().contains("phonepe")) {
                java.util.List<CharSequence> textList = event.getText();
                if (textList != null && !textList.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (CharSequence t : textList) {
                        sb.append(t).append(" ");
                    }
                    String notificationText = sb.toString().trim();
                    savePhonePeTransaction(notificationText);
                }
            }
        }
    }

    private void savePhonePeTransaction(String text) {
        if (text == null || text.trim().isEmpty()) return;

        String lower = text.toLowerCase();
        if (!lower.contains("paid") && !lower.contains("received") && !lower.contains("sent") && 
            !lower.contains("credited") && !lower.contains("debited") && !lower.contains("success") && !lower.contains("transfer")) {
            return;
        }

        double amount = 0.0;
        String type = "debit";

        if (lower.contains("received") || lower.contains("credited")) {
            type = "credit";
        }

        try {
            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(?:rs\\.?|₹|inr)\\s*([\\d,]+\\.?\\d*)", java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                String amtStr = matcher.group(1).replace(",", "");
                amount = Double.parseDouble(amtStr);
            }
        } catch (Exception ignored) {
        }

        if (amount > 0.0) {
            try {
                org.json.JSONObject tx = new org.json.JSONObject();
                tx.put("amount", amount);
                tx.put("type", type);
                tx.put("details", text.trim());
                tx.put("timestamp", System.currentTimeMillis());

                org.json.JSONArray existing = new org.json.JSONArray(AppConfig.phonepeTransactions(this));
                org.json.JSONArray updated = new org.json.JSONArray();
                updated.put(tx);
                for (int i = 0; i < existing.length() && i < 49; i++) {
                    updated.put(existing.opt(i));
                }
                AppConfig.setPhonepeTransactions(this, updated.toString());
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onInterrupt() {
    }

    private boolean isSystemPanelEvent(AccessibilityEvent event) {
        int type = event.getEventType();
        return type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOWS_CHANGED;
    }

    private void blockAndReturnHome() {
        performGlobalAction(GLOBAL_ACTION_BACK);
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }
}
