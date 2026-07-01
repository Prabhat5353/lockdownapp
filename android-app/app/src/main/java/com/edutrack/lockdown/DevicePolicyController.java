package com.edutrack.lockdown;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.os.UserManager;
import android.telecom.TelecomManager;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class DevicePolicyController {
    private final Context context;
    private final DevicePolicyManager dpm;
    private final ComponentName admin;

    DevicePolicyController(Context context) {
        this.context = context;
        this.dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        this.admin = new ComponentName(context, EduTrackDeviceAdminReceiver.class);
    }

    boolean isDeviceOwner() {
        return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
    }

    boolean canBlockQuickSettings() {
        return isDeviceOwner();
    }

    void requestBasicAdmin(Activity activity) {
        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
        activity.startActivity(intent);
    }

    void requestDefaultLauncher(Activity activity) {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roleManager = (RoleManager) context.getSystemService(Context.ROLE_SERVICE);
            if (roleManager != null
                    && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)
                    && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                activity.startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME), 40);
                return;
            }
        }
        activity.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    boolean isDefaultLauncher() {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_HOME);
        ComponentName home = intent.resolveActivity(context.getPackageManager());
        return home != null && context.getPackageName().equals(home.getPackageName());
    }

    void enterLockdown(Activity activity, String allowedCsv) {
        Set<String> allowed = parsePackages(allowedCsv);
        allowed.add(context.getPackageName());
        allowed.addAll(defaultAllowedPackages());

        if (isDeviceOwner()) {
            dpm.setLockTaskPackages(admin, allowed.toArray(new String[0]));
            if (Build.VERSION.SDK_INT >= 28) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE);
            }
            setLockdownSystemUiDisabled(true);
            setKioskRestrictions(true);
            setKioskHomePreferred(true);
            suspendDisallowedPackages(allowed, true);
            activity.startLockTask();
        }

        AppConfig.setLockdownEnabled(context, true);
    }

    void reapplyLockdown(Activity activity) {
        if (AppConfig.lockdownEnabled(context)) {
            enterLockdown(activity, AppConfig.allowedApps(context));
        }
    }

    void ensurePackageCanLaunch(String packageName) {
        if (!isDeviceOwner()) return;
        Set<String> allowed = parsePackages(AppConfig.allowedApps(context));
        allowed.add(packageName);
        allowed.add(context.getPackageName());
        allowed.addAll(defaultAllowedPackages());
        dpm.setLockTaskPackages(admin, allowed.toArray(new String[0]));
        setLockdownSystemUiDisabled(true);
        setKioskRestrictions(true);
        try {
            dpm.setPackagesSuspended(admin, new String[]{packageName}, false);
        } catch (RuntimeException ignored) {
        }
    }

    void exitLockdown(Activity activity) {
        try {
            activity.stopLockTask();
        } catch (IllegalStateException ignored) {
        }
        if (isDeviceOwner()) {
            setLockdownSystemUiDisabled(false);
            setKioskRestrictions(false);
            setKioskHomePreferred(false);
            suspendDisallowedPackages(new LinkedHashSet<>(), false);
        }
        AppConfig.setLockdownEnabled(context, false);
    }

    void openWifiSettings(Activity activity) {
        launchTemporarySettingsPanel(activity, new Intent(Settings.ACTION_WIFI_SETTINGS));
    }

    void openBrightnessSettings(Activity activity) {
        launchTemporarySettingsPanel(activity, new Intent(Settings.ACTION_DISPLAY_SETTINGS));
    }

    void openMobileNetworkSettings(Activity activity) {
        Intent intent = new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS);
        if (intent.resolveActivity(context.getPackageManager()) == null) {
            intent = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
        }
        launchTemporarySettingsPanel(activity, intent);
    }

    void openDialer(Activity activity) {
        String dialer = defaultDialerPackage();
        if (dialer != null) ensurePackageCanLaunch(dialer);
        Intent intent = new Intent(Intent.ACTION_DIAL);
        activity.startActivity(intent);
    }

    Set<String> defaultAllowedPackages() {
        Set<String> packages = new LinkedHashSet<>();
        packages.addAll(defaultLauncherPackages());
        return packages;
    }

    void blockSettingsApp() {
        if (!isDeviceOwner()) return;
        try {
            dpm.setPackagesSuspended(admin, new String[]{"com.android.settings"}, true);
        } catch (RuntimeException ignored) {
        }
    }

    Set<String> defaultLauncherPackages() {
        Set<String> packages = new LinkedHashSet<>();
        packages.add("com.android.phone");
        packages.add("com.android.contacts");
        packages.add("com.google.android.dialer");
        packages.add("com.google.android.contacts");
        packages.add("com.google.android.apps.messaging");
        String dialer = defaultDialerPackage();
        if (dialer != null) packages.add(dialer);
        String sms = Telephony.Sms.getDefaultSmsPackage(context);
        if (sms != null) packages.add(sms);
        return packages;
    }

    private String defaultDialerPackage() {
        TelecomManager telecom = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
        return telecom == null ? null : telecom.getDefaultDialerPackage();
    }

    private void launchTemporarySettingsPanel(Activity activity, Intent intent) {
        AppConfig.allowSettingsTemporarily(context, 30000L);
        if (isDeviceOwner()) {
            ensurePackageCanLaunch("com.android.settings");
        }
        activity.startActivity(intent);
    }

    private void suspendDisallowedPackages(Set<String> allowed, boolean suspend) {
        PackageManager pm = context.getPackageManager();
        List<String> targets = new ArrayList<>();
        for (ApplicationInfo info : pm.getInstalledApplications(0)) {
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (info.packageName.equals(context.getPackageName())) continue;
            if (suspend && allowed.contains(info.packageName)) continue;
            targets.add(info.packageName);
        }
        if (targets.isEmpty()) return;
        try {
            dpm.setPackagesSuspended(admin, targets.toArray(new String[0]), suspend);
        } catch (RuntimeException ignored) {
            // Some packages cannot be suspended even by device owner.
        }
    }

    private void setKioskRestrictions(boolean enabled) {
        setRestriction(UserManager.DISALLOW_ADD_USER, enabled);
        setRestriction(UserManager.DISALLOW_APPS_CONTROL, enabled);
        setRestriction(UserManager.DISALLOW_FACTORY_RESET, enabled);
        setRestriction(UserManager.DISALLOW_SAFE_BOOT, enabled);
        setRestriction(UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA, enabled);
        setRestriction(UserManager.DISALLOW_ADJUST_VOLUME, enabled);
        setRestriction(UserManager.DISALLOW_CONFIG_WIFI, enabled);
        setRestriction(UserManager.DISALLOW_CONFIG_BLUETOOTH, enabled);
        setRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS, enabled);
        setRestriction(UserManager.DISALLOW_CONFIG_CREDENTIALS, enabled);
        setRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, enabled);
        setRestriction(UserManager.DISALLOW_UNINSTALL_APPS, enabled);
    }

    private void setLockdownSystemUiDisabled(boolean disabled) {
        try {
            dpm.setStatusBarDisabled(admin, disabled);
        } catch (RuntimeException ignored) {
        }
        try {
            dpm.setKeyguardDisabled(admin, disabled);
        } catch (RuntimeException ignored) {
        }
    }

    private void setRestriction(String restriction, boolean enabled) {
        try {
            if (enabled) {
                dpm.addUserRestriction(admin, restriction);
            } else {
                dpm.clearUserRestriction(admin, restriction);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private void setKioskHomePreferred(boolean enabled) {
        if (enabled) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
            filter.addCategory(Intent.CATEGORY_HOME);
            filter.addCategory(Intent.CATEGORY_DEFAULT);
            dpm.addPersistentPreferredActivity(admin, filter, new ComponentName(context, MainActivity.class));
        } else {
            dpm.clearPackagePersistentPreferredActivities(admin, context.getPackageName());
        }
    }

    static Set<String> parsePackages(String csv) {
        Set<String> packages = new LinkedHashSet<>();
        if (csv == null) return packages;
        for (String part : csv.split(",")) {
            String clean = part.trim();
            if (!clean.isEmpty()) packages.add(clean);
        }
        return packages;
    }
}
