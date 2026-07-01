package com.edutrack.lockdown;

import android.content.Context;

import java.io.OutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

final class ApiClient {
    private ApiClient() {
    }

    static void postTelemetry(Context context, String telemetryJson) throws Exception {
        String path = "/api/lockdown/device/devices/" + AppConfig.deviceId(context) + "/telemetry";
        request(context, "POST", path, telemetryJson);
    }

    static void testBackend(Context context) throws Exception {
        request(context, "GET", "/api/health", null);
    }

    static void registerDevice(Context context) throws Exception {
        String body = "{"
                + "\"deviceId\":\"" + escape(AppConfig.deviceId(context)) + "\","
                + "\"studentId\":\"" + escape(AppConfig.studentId(context)) + "\","
                + "\"deviceName\":\"Android student phone\","
                + "\"deviceModel\":\"" + escape(android.os.Build.MODEL) + "\","
                + "\"deviceManufacturer\":\"" + escape(android.os.Build.MANUFACTURER) + "\","
                + "\"macAddress\":\"" + escape(getMacAddress()) + "\""
                + "}";
        request(context, "POST", "/api/lockdown/device/register", body);
    }

    static String claimPairingCode(Context context, String code) throws Exception {
        String body = "{"
                + "\"code\":\"" + escape(code) + "\","
                + "\"deviceId\":\"" + escape(AppConfig.deviceId(context)) + "\","
                + "\"deviceName\":\"Android student phone\","
                + "\"deviceModel\":\"" + escape(android.os.Build.MODEL) + "\","
                + "\"deviceManufacturer\":\"" + escape(android.os.Build.MANUFACTURER) + "\","
                + "\"macAddress\":\"" + escape(getMacAddress()) + "\""
                + "}";
        String response = request(context, "POST", "/api/lockdown/device/pairing-codes/claim", body);
        JSONObject result = new JSONObject(response);
        JSONObject data = result.optJSONObject("data");
        if (data == null) data = result;
        String studentId = data.optString("studentId", "");
        if (!studentId.isEmpty()) {
            AppConfig.setStudentId(context, studentId);
        }
        String deviceToken = data.optString("deviceToken", "");
        if (!deviceToken.isEmpty()) {
            AppConfig.setDeviceToken(context, deviceToken);
        }
        JSONObject policy = data.optJSONObject("policy");
        if (policy != null) {
            AppConfig.setAllowedApps(context, AppConfig.joinPackages(policy.optJSONArray("allowedApps")));
            AppConfig.setAllowedSettings(
                    context,
                    policy.optBoolean("allowWifiSettings", true),
                    policy.optBoolean("allowBrightnessControl", true),
                    policy.optBoolean("allowMobileNetworkSettings", true),
                    policy.optBoolean("allowCalling", true)
            );
            AppConfig.setLockdownEnabled(context, policy.optBoolean("lockdownEnabled", false));
            AppConfig.setLockdownWallpaperUrl(context, policy.optString("lockdownWallpaperUrl", ""));
            syncParentCode(context, policy);
        }
        return data.optString("studentName", studentId);
    }

    static void putPolicy(Context context, boolean lockdownEnabled) throws Exception {
        putPolicy(context, lockdownEnabled, null);
    }

    static void putPolicy(Context context, boolean lockdownEnabled, String parentExitCode) throws Exception {
        StringBuilder apps = new StringBuilder();
        int index = 0;
        for (String packageName : DevicePolicyController.parsePackages(AppConfig.allowedApps(context))) {
            if (index++ > 0) apps.append(",");
            apps.append("\"").append(escape(packageName)).append("\"");
        }
        StringBuilder body = new StringBuilder();
        body.append("{");
        body.append("\"lockdownEnabled\":").append(lockdownEnabled).append(",");
        body.append("\"allowedApps\":[").append(apps).append("],");
        body.append("\"allowWifiSettings\":").append(AppConfig.allowWifi(context)).append(",");
        body.append("\"allowBrightnessControl\":").append(AppConfig.allowBrightness(context)).append(",");
        body.append("\"allowMobileNetworkSettings\":").append(AppConfig.allowMobileNetwork(context)).append(",");
        body.append("\"allowCalling\":").append(AppConfig.allowCalling(context)).append(",");
        if (parentExitCode != null) {
            body.append("\"parentExitCode\":\"").append(escape(parentExitCode)).append("\",");
        }
        body.append("\"lockdownWallpaperUrl\":\"").append(escape(AppConfig.lockdownWallpaperUrl(context))).append("\"");
        body.append("}");
        request(context, "PUT", "/api/lockdown/device/students/" + AppConfig.studentId(context) + "/policy", body.toString());
    }

    static boolean syncPolicy(Context context) throws Exception {
        String response = request(context, "GET", "/api/lockdown/device/students/" + AppConfig.studentId(context) + "/policy", null);
        if (response == null || response.equals("null") || response.isEmpty()) return false;
        JSONObject result = new JSONObject(response);
        JSONObject policy = result.optJSONObject("data");
        if (policy == null) policy = result;
        AppConfig.setAllowedApps(context, AppConfig.joinPackages(policy.optJSONArray("allowedApps")));
        AppConfig.setAllowedSettings(
                context,
                policy.optBoolean("allowWifiSettings", true),
                policy.optBoolean("allowBrightnessControl", true),
                policy.optBoolean("allowMobileNetworkSettings", true),
                policy.optBoolean("allowCalling", true)
        );
        AppConfig.setLockdownEnabled(context, policy.optBoolean("lockdownEnabled", false));
        AppConfig.setLockdownWallpaperUrl(context, policy.optString("lockdownWallpaperUrl", ""));
        syncParentCode(context, policy);
        return AppConfig.lockdownEnabled(context);
    }

    static void postSubjectMark(Context context, String subjectName, double score, double maxScore) throws Exception {
        String body = "{"
                + "\"subjectName\":\"" + escape(subjectName) + "\","
                + "\"score\":" + score + ","
                + "\"maxScore\":" + maxScore + ","
                + "\"uploadedBy\":\"parent\""
                + "}";
        String response = request(context, "POST",
                "/api/lockdown/device/students/" + AppConfig.studentId(context) + "/marks", body);
        cacheAcademics(context, response);
    }

    static void syncAcademics(Context context) throws Exception {
        String response = request(context, "GET",
                "/api/lockdown/device/students/" + AppConfig.studentId(context) + "/academics", null);
        cacheAcademics(context, response);
    }

    private static void cacheAcademics(Context context, String response) throws Exception {
        JSONObject result = new JSONObject(response);
        JSONObject data = result.optJSONObject("data");
        if (data == null) data = result.optJSONObject("academics");
        if (data == null) data = result;
        JSONArray subjects = data.optJSONArray("subjects");
        if (subjects == null) subjects = data.optJSONArray("marks");
        if (subjects != null) {
            AppConfig.setAcademicMarks(context, subjects.toString());
        }
        JSONObject prediction = data.optJSONObject("prediction");
        if (prediction != null) {
            AppConfig.setAcademicPrediction(context, prediction.toString());
        }
    }

    private static void syncParentCode(Context context, JSONObject policy) {
        String parentExitCode = policy.optString("parentExitCode", "").trim();
        if (parentExitCode.length() >= 3) {
            ParentCodeStore.setCode(context, parentExitCode);
        }
    }

    private static String request(Context context, String method, String path, String body) throws Exception {
        String base = AppConfig.apiBase(context);
        URL url = new URL(base.replaceAll("/+$", "") + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("content-type", "application/json");
        connection.setRequestProperty("x-api-key", AppConfig.apiKey(context));
        connection.setRequestProperty("x-device-id", AppConfig.deviceId(context));
        String deviceToken = AppConfig.deviceToken(context);
        if (!deviceToken.isEmpty()) {
            connection.setRequestProperty("x-device-token", deviceToken);
        }
        if (body != null) {
            connection.setDoOutput(true);
            try (OutputStream stream = connection.getOutputStream()) {
                stream.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            InputStream errorStream = connection.getErrorStream();
            String errorBody = "";
            if (errorStream != null) {
                errorBody = new String(errorStream.readAllBytes(), StandardCharsets.UTF_8);
            }
            String message = "API returned HTTP " + status;
            if (!errorBody.isEmpty()) {
                try {
                    JSONObject error = new JSONObject(errorBody);
                    message = error.optString("message", message);
                } catch (Exception ignored) {
                    message = errorBody;
                }
            }
            throw new IllegalStateException(message);
        }
        try (InputStream stream = connection.getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static String getMacAddress() {
        try {
            java.util.List<java.net.NetworkInterface> interfaces = java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces());
            for (java.net.NetworkInterface nif : interfaces) {
                if (nif.isLoopback()) continue;
                byte[] macBytes = nif.getHardwareAddress();
                if (macBytes != null && macBytes.length > 0) {
                    StringBuilder sb = new StringBuilder();
                    for (byte b : macBytes) {
                        sb.append(String.format("%02X:", b));
                    }
                    if (sb.length() > 0) {
                        sb.deleteCharAt(sb.length() - 1);
                    }
                    return sb.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return "02:00:00:00:00:00";
    }

    static boolean verifyExitCodeOnline(Context context, String enteredCode) {
        try {
            String path = "/api/lockdown/device/students/" + AppConfig.studentId(context) + "/policy";
            String response = request(context, "GET", path, null);
            if (response == null || response.isEmpty()) return false;
            org.json.JSONObject result = new org.json.JSONObject(response);
            org.json.JSONObject policy = result.optJSONObject("data");
            if (policy == null) policy = result;
            String correctCode = policy.optString("parentExitCode", "999").trim();
            return correctCode.equals(enteredCode.trim());
        } catch (Exception e) {
            return false;
        }
    }

    static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
