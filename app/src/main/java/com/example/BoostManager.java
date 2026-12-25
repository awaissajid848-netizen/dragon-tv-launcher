package com.example;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.List;

/**
 * Safely asks Android to stop non-protected optional background processes
 * to reclaim RAM on low-memory Smart TVs. Never kills self, SmartTube,
 * Wi-Fi, networking, display, input, settings, or essential system packages.
 */
public final class BoostManager {

    private static final long MB = 1024L * 1024L;

    private BoostManager() {
    }

    public static final class BoostResult {
        public final int packagesRequested;
        public final long freeBeforeMb;
        public final long freeAfterMb;
        public final long reclaimedMb;

        public BoostResult(int packagesRequested, long freeBeforeMb, long freeAfterMb) {
            this.packagesRequested = packagesRequested;
            this.freeBeforeMb = freeBeforeMb;
            this.freeAfterMb = freeAfterMb;
            long delta = freeAfterMb - freeBeforeMb;
            this.reclaimedMb = delta > 0L ? delta : 0L;
        }
    }

    public static BoostResult boostMemory(Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return new BoostResult(0, 0L, 0L);
        }
        long beforeMb = readFreeMb(am);
        int requested = 0;

        String selfPkg = context.getPackageName();
        String customSmartTube = SmartTubeManager.getConfiguredPackage(context);
        PackageManager pm = context.getPackageManager();

        List<ApplicationInfo> apps;
        try {
            apps = pm.getInstalledApplications(0);
        } catch (RuntimeException e) {
            return new BoostResult(0, beforeMb, beforeMb);
        }

        for (int i = 0; i < apps.size(); i++) {
            ApplicationInfo ai = apps.get(i);
            if (ai == null || ai.packageName == null) {
                continue;
            }
            // Only target non-protected third-party optional apps
            boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (isSystem) {
                continue;
            }
            if (CleanupManager.isProtectedPackage(ai.packageName, selfPkg, customSmartTube)) {
                continue;
            }
            try {
                am.killBackgroundProcesses(ai.packageName);
                requested++;
            } catch (SecurityException ignored) {
                // Skip safely.
            } catch (RuntimeException ignored) {
                // Skip safely.
            }
        }

        long afterMb = readFreeMb(am);
        return new BoostResult(requested, beforeMb, afterMb);
    }

    private static long readFreeMb(ActivityManager am) {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        return info.availMem / MB;
    }
}
