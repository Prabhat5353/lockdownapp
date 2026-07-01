package com.edutrack.lockdown;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.telephony.CellIdentityGsm;
import android.telephony.CellIdentityLte;
import android.telephony.CellIdentityNr;
import android.telephony.CellIdentityWcdma;
import android.telephony.CellInfo;
import android.telephony.CellInfoGsm;
import android.telephony.CellInfoLte;
import android.telephony.CellInfoNr;
import android.telephony.CellInfoWcdma;
import android.telephony.TelephonyManager;

import java.util.List;

final class TelemetryCollector {
    private TelemetryCollector() {
    }

    static String collect(Context context) {
        StringBuilder json = new StringBuilder();
        boolean usageAccess = hasUsageAccess(context);
        String usage = usageJson(context);
        json.append("{");
        json.append("\"usage\":").append(usage).append(",");
        json.append("\"location\":").append(locationJson(context)).append(",");
        json.append("\"cellTowers\":").append(cellTowerJson(context)).append(",");
        json.append("\"phonepeTransactions\":").append(AppConfig.phonepeTransactions(context)).append(",");
        json.append("\"smsTransactions\":").append(AppConfig.smsTransactions(context)).append(",");
        json.append("\"lockdown\":{\"allowedApps\":\"")
                .append(ApiClient.escape(AppConfig.allowedApps(context)))
                .append("\",\"usageAccess\":")
                .append(usageAccess)
                .append(",\"locationPermission\":")
                .append(hasLocationPermission(context))
                .append(",\"sampledAt\":")
                .append(System.currentTimeMillis())
                .append("}");
        json.append("}");
        return json.toString();
    }

    private static String usageJson(Context context) {
        if (!hasUsageAccess(context)) return "[]";
        UsageStatsManager manager = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        if (manager == null) return "[]";
        long end = System.currentTimeMillis();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long start = cal.getTimeInMillis();
        List<UsageStats> stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end);
        StringBuilder json = new StringBuilder("[");
        int count = 0;
        for (UsageStats stat : stats) {
            long total = stat.getTotalTimeInForeground();
            if (total <= 0) continue;
            if (count++ > 0) json.append(",");
            String packageName = stat.getPackageName();
            int launchCount = AppConfig.getLaunchCount(context, packageName);
            try {
                java.lang.reflect.Method method = stat.getClass().getMethod("getAppLaunchCount");
                Object result = method.invoke(stat);
                if (result instanceof Integer) {
                    int systemLaunches = (Integer) result;
                    if (systemLaunches > launchCount) {
                        launchCount = systemLaunches;
                    }
                }
            } catch (Exception ignored) {
            }
            json.append("{\"packageName\":\"")
                    .append(ApiClient.escape(packageName))
                    .append("\",\"label\":\"")
                    .append(ApiClient.escape(appLabel(context, packageName)))
                    .append("\",\"totalTimeMs\":")
                    .append(total)
                    .append(",\"launchCount\":")
                    .append(launchCount)
                    .append("}");
        }
        json.append("]");
        return json.toString();
    }

    private static String locationJson(Context context) {
        if (!hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                && !hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            return "null";
        }
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) return "null";
        Location location = newest(
                safeLastLocation(manager, LocationManager.GPS_PROVIDER),
                safeLastLocation(manager, LocationManager.NETWORK_PROVIDER)
        );
        if (location == null) return "null";
        return "{"
                + "\"latitude\":" + location.getLatitude() + ","
                + "\"longitude\":" + location.getLongitude() + ","
                + "\"accuracyMeters\":" + location.getAccuracy() + ","
                + "\"provider\":\"" + ApiClient.escape(location.getProvider()) + "\","
                + "\"time\":" + location.getTime()
                + "}";
    }

    private static String cellTowerJson(Context context) {
        if (!hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)) return "[]";
        TelephonyManager manager = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        if (manager == null) return "[]";
        try {
            List<CellInfo> cells = manager.getAllCellInfo();
            if (cells == null) return "[]";
            StringBuilder json = new StringBuilder("[");
            int count = 0;
            for (CellInfo cell : cells) {
                String item = cellJson(cell);
                if (item == null) continue;
                if (count++ > 0) json.append(",");
                json.append(item);
            }
            json.append("]");
            return json.toString();
        } catch (RuntimeException ignored) {
            return "[]";
        }
    }

    private static String cellJson(CellInfo cell) {
        if (cell instanceof CellInfoLte) {
            CellIdentityLte id = ((CellInfoLte) cell).getCellIdentity();
            return "{\"type\":\"lte\",\"mcc\":" + id.getMcc()
                    + ",\"mnc\":" + id.getMnc()
                    + ",\"tac\":" + id.getTac()
                    + ",\"ci\":" + id.getCi()
                    + ",\"registered\":" + cell.isRegistered() + "}";
        }
        if (cell instanceof CellInfoGsm) {
            CellIdentityGsm id = ((CellInfoGsm) cell).getCellIdentity();
            return "{\"type\":\"gsm\",\"mcc\":" + id.getMcc()
                    + ",\"mnc\":" + id.getMnc()
                    + ",\"lac\":" + id.getLac()
                    + ",\"cid\":" + id.getCid()
                    + ",\"registered\":" + cell.isRegistered() + "}";
        }
        if (cell instanceof CellInfoWcdma) {
            CellIdentityWcdma id = ((CellInfoWcdma) cell).getCellIdentity();
            return "{\"type\":\"wcdma\",\"mcc\":" + id.getMcc()
                    + ",\"mnc\":" + id.getMnc()
                    + ",\"lac\":" + id.getLac()
                    + ",\"cid\":" + id.getCid()
                    + ",\"registered\":" + cell.isRegistered() + "}";
        }
        if (android.os.Build.VERSION.SDK_INT >= 29 && cell instanceof CellInfoNr) {
            CellIdentityNr id = (CellIdentityNr) ((CellInfoNr) cell).getCellIdentity();
            return "{\"type\":\"nr\",\"mcc\":\"" + ApiClient.escape(id.getMccString())
                    + "\",\"mnc\":\"" + ApiClient.escape(id.getMncString())
                    + "\",\"nci\":" + id.getNci()
                    + ",\"tac\":" + id.getTac()
                    + ",\"registered\":" + cell.isRegistered() + "}";
        }
        return null;
    }

    private static Location safeLastLocation(LocationManager manager, String provider) {
        try {
            return manager.getLastKnownLocation(provider);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Location newest(Location first, Location second) {
        if (first == null) return second;
        if (second == null) return first;
        return first.getTime() >= second.getTime() ? first : second;
    }

    private static boolean hasPermission(Context context, String permission) {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean hasLocationPermission(Context context) {
        return hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                || hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    private static boolean hasUsageAccess(Context context) {
        AppOpsManager appOps = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
        if (appOps == null) return false;
        int mode = appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.getPackageName()
        );
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private static String appLabel(Context context, String packageName) {
        try {
            PackageManager pm = context.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (Exception ignored) {
            return packageName;
        }
    }
}
