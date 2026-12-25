package com.example;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Safely inspects installed applications, categorizes optional user apps,
 * optional system apps, and protected critical Android components.
 * Never bypasses Android permissions or disables essential packages.
 */
public final class CleanupManager {

    public static final int CATEGORY_USER_OPTIONAL = 0;
    public static final int CATEGORY_SYSTEM_OPTIONAL = 1;
    public static final int CATEGORY_PROTECTED = 2;

    private static final Set<String> EXACT_PROTECTED = new HashSet<String>();
    private static final String[] PROTECTED_PREFIXES = new String[] {
            "com.android.providers.",
            "com.android.inputmethod.",
            "com.android.wifi",
            "com.android.networkstack",
            "com.android.tv.settings",
            "com.google.android.inputmethod."
    };
    private static final String[] PROTECTED_KEYWORDS = new String[] {
            "systemui",
            "packageinstaller",
            "permissioncontroller",
            "wifi",
            "wlan",
            "bluetooth",
            "tvinput",
            "hdmi",
            "display",
            "keychain",
            "webview"
    };

    static {
        EXACT_PROTECTED.add("android");
        EXACT_PROTECTED.add("com.android.settings");
        EXACT_PROTECTED.add("com.android.systemui");
        EXACT_PROTECTED.add("com.android.phone");
        EXACT_PROTECTED.add("com.android.server.telecom");
        EXACT_PROTECTED.add("com.android.packageinstaller");
        EXACT_PROTECTED.add("com.google.android.packageinstaller");
        EXACT_PROTECTED.add("com.android.defcontainer");
        EXACT_PROTECTED.add("com.android.shell");
        EXACT_PROTECTED.add("com.android.keychain");
        EXACT_PROTECTED.add("com.android.externalstorage");
        EXACT_PROTECTED.add("com.android.documentsui");
        EXACT_PROTECTED.add("com.android.bluetooth");
        EXACT_PROTECTED.add("com.android.inputdevices");
        EXACT_PROTECTED.add("com.google.android.gms");
        EXACT_PROTECTED.add("com.google.android.gsf");
        EXACT_PROTECTED.add("com.android.vending");
    }

    private CleanupManager() {
    }

    public static final class AppEntry {
        public final String packageName;
        public final String label;
        public final boolean isSystemApp;
        public final boolean isEnabled;
        public final int category;
        public final String impactDescription;

        public AppEntry(
                String packageName,
                String label,
                boolean isSystemApp,
                boolean isEnabled,
                int category,
                String impactDescription) {
            this.packageName = packageName;
            this.label = label;
            this.isSystemApp = isSystemApp;
            this.isEnabled = isEnabled;
            this.category = category;
            this.impactDescription = impactDescription;
        }
    }

    public static final class ScanResult {
        public final List<AppEntry> optionalUserApps = new ArrayList<AppEntry>();
        public final List<AppEntry> optionalSystemApps = new ArrayList<AppEntry>();
        public final List<AppEntry> protectedApps = new ArrayList<AppEntry>();
    }

    public static boolean isProtectedPackage(
            String packageName,
            String selfPackageName,
            String customSmartTubePackage) {
        if (packageName == null || packageName.length() == 0) {
            return true;
        }
        if (packageName.equals(selfPackageName)) {
            return true;
        }
        if (SmartTubeManager.isKnownSmartTubePackage(packageName, customSmartTubePackage)) {
            return true;
        }
        if (EXACT_PROTECTED.contains(packageName)) {
            return true;
        }
        for (int i = 0; i < PROTECTED_PREFIXES.length; i++) {
            if (packageName.startsWith(PROTECTED_PREFIXES[i])) {
                return true;
            }
        }
        String lower = packageName.toLowerCase(Locale.US);
        for (int i = 0; i < PROTECTED_KEYWORDS.length; i++) {
            if (lower.contains(PROTECTED_KEYWORDS[i])) {
                return true;
            }
        }
        return false;
    }

    public static ScanResult scanInstalledApps(Context context) {
        ScanResult result = new ScanResult();
        PackageManager pm = context.getPackageManager();
        String selfPkg = context.getPackageName();
        String customSmartTube = SmartTubeManager.getConfiguredPackage(context);

        List<ApplicationInfo> apps;
        try {
            apps = pm.getInstalledApplications(0);
        } catch (RuntimeException e) {
            return result;
        }

        for (int i = 0; i < apps.size(); i++) {
            ApplicationInfo ai = apps.get(i);
            if (ai == null || ai.packageName == null) {
                continue;
            }
            boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean isUpdatedSystem = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
            boolean treatAsSystem = isSystem || isUpdatedSystem;
            boolean isProtected = isProtectedPackage(ai.packageName, selfPkg, customSmartTube);

            CharSequence rawLabel = ai.loadLabel(pm);
            String label = rawLabel != null && rawLabel.length() > 0
                    ? rawLabel.toString()
                    : ai.packageName;

            int category;
            String impact;
            if (isProtected) {
                category = CATEGORY_PROTECTED;
                impact = buildProtectedReason(ai.packageName, selfPkg, customSmartTube);
            } else if (treatAsSystem) {
                category = CATEGORY_SYSTEM_OPTIONAL;
                impact = "Preinstalled system package. Disabling it via App Info may reduce RAM "
                        + "usage, but verify you do not need it before turning it off. "
                        + "You can re-enable it anytime in Android Settings -> Apps -> Disabled.";
            } else {
                category = CATEGORY_USER_OPTIONAL;
                impact = "Optional third-party application. Uninstalling or disabling it frees "
                        + "storage and prevents background memory usage without affecting Android "
                        + "system services or SmartTube.";
            }

            AppEntry entry = new AppEntry(
                    ai.packageName,
                    label,
                    treatAsSystem,
                    ai.enabled,
                    category,
                    impact);

            if (category == CATEGORY_PROTECTED) {
                result.protectedApps.add(entry);
            } else if (category == CATEGORY_SYSTEM_OPTIONAL) {
                result.optionalSystemApps.add(entry);
            } else {
                result.optionalUserApps.add(entry);
            }
        }

        Comparator<AppEntry> byLabel = new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        };
        Collections.sort(result.optionalUserApps, byLabel);
        Collections.sort(result.optionalSystemApps, byLabel);
        Collections.sort(result.protectedApps, byLabel);
        return result;
    }

    private static String buildProtectedReason(
            String pkg,
            String selfPkg,
            String customSmartTube) {
        if (pkg.equals(selfPkg)) {
            return "Protected: Dragon TV Launcher itself.";
        }
        if (SmartTubeManager.isKnownSmartTubePackage(pkg, customSmartTube)) {
            return "Protected: primary SmartTube streaming application.";
        }
        return "Protected critical Android package required for Wi-Fi, networking, display, "
                + "remote input, settings, or package management. Do not disable.";
    }

    public static boolean openAppInfoSettings(Activity activity, String packageName) {
        if (activity == null || packageName == null) {
            return false;
        }
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + packageName));
        if (intent.resolveActivity(activity.getPackageManager()) == null) {
            return false;
        }
        try {
            activity.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static boolean openUninstallDialog(Activity activity, String packageName) {
        if (activity == null || packageName == null) {
            return false;
        }
        Intent intent = new Intent(Intent.ACTION_DELETE);
        intent.setData(Uri.parse("package:" + packageName));
        if (intent.resolveActivity(activity.getPackageManager()) == null) {
            return false;
        }
        try {
            activity.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
