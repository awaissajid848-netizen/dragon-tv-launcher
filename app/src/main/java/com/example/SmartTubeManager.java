package com.example;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;

/**
 * Handles SmartTube package detection, configurable package override,
 * Android 4.0 compatibility reporting, and safe launching.
 * Pure native Java compatible down to API 14.
 */
public final class SmartTubeManager {

    public static final int SMARTTUBE_MIN_API = 17; // Android 4.2 Jelly Bean MR1
    public static final String PREFS_NAME = "dragon_tv_prefs";
    public static final String KEY_SMARTTUBE_PACKAGE = "smarttube_package";

    /**
     * Known SmartTube package identifiers across current and legacy releases.
     * Checked in priority order when no custom override is configured.
     */
    public static final String[] KNOWN_PACKAGES = new String[] {
            "org.smarttube.stable",
            "org.smarttube.beta",
            "com.teamsmart.videomanager.tv",
            "com.liskovsoft.smarttubetv",
            "com.liskovsoft.smarttubetv.beta",
            "com.liskovsoft.smarttubetv2",
            "com.liskovsoft.videomanager"
    };

    private SmartTubeManager() {
    }

    public static final class SmartTubeStatus {
        public final boolean installed;
        public final String packageName;
        public final String versionName;
        public final long versionCode;
        public final boolean isCustomOverride;
        public final boolean hasLaunchIntent;
        public final boolean isOsBelowSmartTubeMin;

        public SmartTubeStatus(
                boolean installed,
                String packageName,
                String versionName,
                long versionCode,
                boolean isCustomOverride,
                boolean hasLaunchIntent,
                boolean isOsBelowSmartTubeMin) {
            this.installed = installed;
            this.packageName = packageName;
            this.versionName = versionName;
            this.versionCode = versionCode;
            this.isCustomOverride = isCustomOverride;
            this.hasLaunchIntent = hasLaunchIntent;
            this.isOsBelowSmartTubeMin = isOsBelowSmartTubeMin;
        }
    }

    public static final class LaunchResult {
        public final boolean launched;
        public final String errorMessage;

        public LaunchResult(boolean launched, String errorMessage) {
            this.launched = launched;
            this.errorMessage = errorMessage;
        }
    }

    public static String getConfiguredPackage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String pkg = prefs.getString(KEY_SMARTTUBE_PACKAGE, "");
        return pkg == null ? "" : pkg.trim();
    }

    public static void setConfiguredPackage(Context context, String packageName) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String normalized = packageName == null ? "" : packageName.trim();
        prefs.edit().putString(KEY_SMARTTUBE_PACKAGE, normalized).commit();
    }

    /**
     * Pure helper for determining whether a given package matches any known SmartTube ID.
     */
    public static boolean isKnownSmartTubePackage(String packageName, String customOverride) {
        if (packageName == null || packageName.length() == 0) {
            return false;
        }
        if (customOverride != null && customOverride.trim().length() > 0
                && packageName.equals(customOverride.trim())) {
            return true;
        }
        for (int i = 0; i < KNOWN_PACKAGES.length; i++) {
            if (KNOWN_PACKAGES[i].equals(packageName)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isOsCompatibleWithSmartTube(int sdkInt) {
        return sdkInt >= SMARTTUBE_MIN_API;
    }

    public static SmartTubeStatus detectStatus(Context context) {
        PackageManager pm = context.getPackageManager();
        String customPkg = getConfiguredPackage(context);
        boolean osBelowMin = !isOsCompatibleWithSmartTube(Build.VERSION.SDK_INT);

        if (!TextUtils.isEmpty(customPkg)) {
            return inspectPackage(pm, customPkg, true, osBelowMin);
        }

        for (int i = 0; i < KNOWN_PACKAGES.length; i++) {
            SmartTubeStatus status = inspectPackage(pm, KNOWN_PACKAGES[i], false, osBelowMin);
            if (status.installed) {
                return status;
            }
        }

        return new SmartTubeStatus(false, KNOWN_PACKAGES[0], "", -1L, false, false, osBelowMin);
    }

    @SuppressWarnings("deprecation")
    private static SmartTubeStatus inspectPackage(
            PackageManager pm,
            String pkgName,
            boolean isCustomOverride,
            boolean osBelowMin) {
        try {
            PackageInfo info = pm.getPackageInfo(pkgName, 0);
            String versionName = info.versionName != null ? info.versionName : "";
            long versionCode;
            if (Build.VERSION.SDK_INT >= 28) {
                versionCode = info.getLongVersionCode();
            } else {
                versionCode = info.versionCode;
            }
            Intent launchIntent = resolveLaunchIntent(pm, pkgName);
            return new SmartTubeStatus(
                    true,
                    pkgName,
                    versionName,
                    versionCode,
                    isCustomOverride,
                    launchIntent != null,
                    osBelowMin);
        } catch (PackageManager.NameNotFoundException e) {
            return new SmartTubeStatus(false, pkgName, "", -1L, isCustomOverride, false, osBelowMin);
        } catch (RuntimeException e) {
            return new SmartTubeStatus(false, pkgName, "", -1L, isCustomOverride, false, osBelowMin);
        }
    }

    private static Intent resolveLaunchIntent(PackageManager pm, String pkgName) {
        Intent intent = null;
        if (Build.VERSION.SDK_INT >= 21) {
            intent = pm.getLeanbackLaunchIntentForPackage(pkgName);
        }
        if (intent == null) {
            intent = pm.getLaunchIntentForPackage(pkgName);
        }
        return intent;
    }

    public static LaunchResult launchSmartTube(Activity activity, SmartTubeStatus status) {
        if (activity == null || status == null || !status.installed) {
            return new LaunchResult(false, "SmartTube is not installed on this device.");
        }
        PackageManager pm = activity.getPackageManager();
        Intent intent = resolveLaunchIntent(pm, status.packageName);
        if (intent == null) {
            return new LaunchResult(
                    false,
                    activity.getString(R.string.smarttube_no_launch_intent));
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            activity.startActivity(intent);
            return new LaunchResult(true, null);
        } catch (ActivityNotFoundException e) {
            return new LaunchResult(false, e.getMessage());
        } catch (SecurityException e) {
            return new LaunchResult(false, e.getMessage());
        } catch (RuntimeException e) {
            return new LaunchResult(false, e.getMessage());
        }
    }

    public static String buildCompatibilityReport(Context context) {
        SmartTubeStatus status = detectStatus(context);
        StringBuilder sb = new StringBuilder();
        sb.append("Device Android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Device Model: ").append(Build.MANUFACTURER)
                .append(" ").append(Build.MODEL).append("\n\n");

        sb.append("1. SmartTube Compatibility:\n");
        if (status.isOsBelowSmartTubeMin) {
            sb.append("INCOMPATIBLE OS: Android 4.0 (API 14/15) is below SmartTube's ")
                    .append("minimum requirement (Android 4.2 / API 17). ")
                    .append("The launcher cannot bypass SmartTube's APK minSdk.\n");
        } else if (Build.VERSION.SDK_INT < 21) {
            sb.append("LIMITED LEGACY SUPPORT: API ").append(Build.VERSION.SDK_INT)
                    .append(" meets SmartTube's declared minSdk 17, but older TLS/media ")
                    .append("stacks on Android 4.2–4.4 may fail playback or HTTPS.\n");
        } else {
            sb.append("COMPATIBLE: API ").append(Build.VERSION.SDK_INT)
                    .append(" meets SmartTube's minimum requirement (API 17+).\n");
        }
        sb.append("Detected package: ")
                .append(status.installed ? status.packageName + " (v" + status.versionName + ")" : "Not installed")
                .append("\n\n");

        sb.append("2. Display Output Switching:\n");
        if (Build.VERSION.SDK_INT >= 23) {
            sb.append("Window display mode API (API 23+) is available for hardware-reported modes. ")
                    .append("Global HDMI output changes still require system settings or root.\n\n");
        } else {
            sb.append("Android ").append(Build.VERSION.RELEASE)
                    .append(" does not provide a public API for third-party apps to change HDMI resolution. ")
                    .append("Use the TV manufacturer Display Settings menu.\n\n");
        }

        sb.append("3. System Cleanup:\n");
        sb.append("Non-root launchers cannot silently disable system packages. ")
                .append("Use Safe System Cleanup to open Android's Uninstall or App Info controls.");
        return sb.toString();
    }
}
