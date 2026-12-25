package com.example;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Inspects real hardware display capabilities and applies only officially supported
 * display mode changes. Never simulates or fakes resolution changes.
 * Named TvDisplayManager to avoid colliding with android.hardware.display.DisplayManager.
 */
public final class TvDisplayManager {

    private static final String KEY_ORIGINAL_MODE_ID = "original_display_mode_id";
    private static final String KEY_ORIGINAL_RES_TEXT = "original_display_res_text";

    private static final String[] INSPECTED_PROPERTIES = new String[] {
            "ro.sf.lcd_density",
            "persist.sys.resolution.aux",
            "sys.display-size",
            "ro.hdmi.resolution",
            "persist.sys.display.resolution"
    };

    private TvDisplayManager() {
    }

    public static final class DisplayModeInfo {
        public final int id;
        public final int width;
        public final int height;
        public final float refreshRate;
        public final boolean isCurrent;
        public final boolean isSwitchable;
        public final String label;

        public DisplayModeInfo(
                int id,
                int width,
                int height,
                float refreshRate,
                boolean isCurrent,
                boolean isSwitchable,
                String label) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.refreshRate = refreshRate;
            this.isCurrent = isCurrent;
            this.isSwitchable = isSwitchable;
            this.label = label;
        }
    }

    public static final class PropertyEntry {
        public final String key;
        public final String value;

        public PropertyEntry(String key, String value) {
            this.key = key;
            this.value = value;
        }
    }

    public static final class DisplayCapabilities {
        public final int currentWidth;
        public final int currentHeight;
        public final float currentRefreshRate;
        public final int densityDpi;
        public final int currentModeId;
        public final String currentSummary;
        public final String originalSummary;
        public final int originalModeId;
        public final boolean canRequestWindowMode;
        public final boolean canOpenSystemSettings;
        public final String restrictionMessage;
        public final List<DisplayModeInfo> supportedModes;
        public final List<PropertyEntry> systemProperties;

        public DisplayCapabilities(
                int currentWidth,
                int currentHeight,
                float currentRefreshRate,
                int densityDpi,
                int currentModeId,
                String currentSummary,
                String originalSummary,
                int originalModeId,
                boolean canRequestWindowMode,
                boolean canOpenSystemSettings,
                String restrictionMessage,
                List<DisplayModeInfo> supportedModes,
                List<PropertyEntry> systemProperties) {
            this.currentWidth = currentWidth;
            this.currentHeight = currentHeight;
            this.currentRefreshRate = currentRefreshRate;
            this.densityDpi = densityDpi;
            this.currentModeId = currentModeId;
            this.currentSummary = currentSummary;
            this.originalSummary = originalSummary;
            this.originalModeId = originalModeId;
            this.canRequestWindowMode = canRequestWindowMode;
            this.canOpenSystemSettings = canOpenSystemSettings;
            this.restrictionMessage = restrictionMessage;
            this.supportedModes = supportedModes;
            this.systemProperties = systemProperties;
        }
    }

    public static final class ApplyResult {
        public final boolean verifiedApplied;
        public final String message;

        public ApplyResult(boolean verifiedApplied, String message) {
            this.verifiedApplied = verifiedApplied;
            this.message = message;
        }
    }

    @SuppressWarnings("deprecation")
    public static int[] readDisplayResolution(Context context) {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            return new int[] { 0, 0 };
        }
        Display display = wm.getDefaultDisplay();
        if (display == null) {
            return new int[] { 0, 0 };
        }
        Point size = new Point();
        if (Build.VERSION.SDK_INT >= 17) {
            display.getRealSize(size);
        } else if (Build.VERSION.SDK_INT >= 13) {
            display.getSize(size);
        } else {
            size.x = display.getWidth();
            size.y = display.getHeight();
        }
        return new int[] { size.x, size.y };
    }

    public static String formatModeLabel(int width, int height, float refreshRate) {
        int hz = Math.round(refreshRate);
        String tier = classifyResolutionTier(width, height);
        if (tier.length() > 0) {
            return tier + "  (" + width + " x " + height + (hz > 0 ? " @ " + hz + " Hz" : "") + ")";
        }
        return width + " x " + height + (hz > 0 ? " @ " + hz + " Hz" : "");
    }

    public static String classifyResolutionTier(int width, int height) {
        int minDim = Math.min(width, height);
        int maxDim = Math.max(width, height);
        if (maxDim >= 3800 || minDim >= 2100) {
            return "4K UHD";
        }
        if (maxDim >= 1900 && minDim >= 1000 && minDim <= 1152) {
            return "1080p";
        }
        if (maxDim >= 1260 && minDim >= 700 && minDim <= 768) {
            return "720p";
        }
        if (maxDim >= 640 && maxDim <= 960 && minDim >= 460 && minDim <= 540) {
            return "480p";
        }
        return "";
    }

    public static DisplayCapabilities inspectCapabilities(Context context) {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Display display = wm != null ? wm.getDefaultDisplay() : null;
        DisplayMetrics metrics = new DisplayMetrics();
        if (display != null) {
            display.getMetrics(metrics);
        }

        int[] res = readDisplayResolution(context);
        int width = res[0];
        int height = res[1];
        float refreshRate = display != null ? display.getRefreshRate() : 0f;
        int currentModeId = 0;

        List<DisplayModeInfo> modes = new ArrayList<DisplayModeInfo>();
        boolean canRequestWindowMode = false;
        String restriction;

        if (Build.VERSION.SDK_INT >= 23 && display != null) {
            Display.Mode activeMode = display.getMode();
            if (activeMode != null) {
                currentModeId = activeMode.getModeId();
                width = activeMode.getPhysicalWidth();
                height = activeMode.getPhysicalHeight();
                refreshRate = activeMode.getRefreshRate();
            }
            Display.Mode[] rawModes = display.getSupportedModes();
            if (rawModes != null && rawModes.length > 0) {
                canRequestWindowMode = rawModes.length > 1;
                for (int i = 0; i < rawModes.length; i++) {
                    Display.Mode m = rawModes[i];
                    boolean isCurrent = (m.getModeId() == currentModeId);
                    modes.add(new DisplayModeInfo(
                            m.getModeId(),
                            m.getPhysicalWidth(),
                            m.getPhysicalHeight(),
                            m.getRefreshRate(),
                            isCurrent,
                            canRequestWindowMode,
                            formatModeLabel(m.getPhysicalWidth(), m.getPhysicalHeight(), m.getRefreshRate())));
                }
                Collections.sort(modes, new Comparator<DisplayModeInfo>() {
                    @Override
                    public int compare(DisplayModeInfo a, DisplayModeInfo b) {
                        int areaA = a.width * a.height;
                        int areaB = b.width * b.height;
                        if (areaA != areaB) {
                            return areaB - areaA;
                        }
                        return Float.compare(b.refreshRate, a.refreshRate);
                    }
                });
            }
            if (canRequestWindowMode) {
                restriction = "Android API " + Build.VERSION.SDK_INT + " allows requesting one of the "
                        + modes.size() + " hardware modes below for this launcher window. "
                        + "Global HDMI output changes across other apps require TV System Settings, "
                        + "vendor SDK, or privileged permissions.";
            } else {
                restriction = "This display hardware reports only 1 fixed output mode ("
                        + width + " x " + height + "). Global scaling cannot be changed by a standard app.";
            }
        } else {
            modes.add(new DisplayModeInfo(
                    0,
                    width,
                    height,
                    refreshRate,
                    true,
                    false,
                    formatModeLabel(width, height, refreshRate)));
            restriction = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT
                    + ") exposes no public API for third-party apps to change display resolution. "
                    + "Changing HDMI/panel output requires root, manufacturer TV APIs, or Android System Settings.";
        }

        String currentSummary = formatModeLabel(width, height, refreshRate);

        SharedPreferences prefs = context.getSharedPreferences(
                SmartTubeManager.PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_ORIGINAL_RES_TEXT)) {
            prefs.edit()
                    .putInt(KEY_ORIGINAL_MODE_ID, currentModeId)
                    .putString(KEY_ORIGINAL_RES_TEXT, currentSummary)
                    .commit();
        }
        int originalModeId = prefs.getInt(KEY_ORIGINAL_MODE_ID, currentModeId);
        String originalSummary = prefs.getString(KEY_ORIGINAL_RES_TEXT, currentSummary);

        Intent settingsIntent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        boolean canOpenSettings = settingsIntent.resolveActivity(context.getPackageManager()) != null;

        List<PropertyEntry> props = readDisplayProperties();

        return new DisplayCapabilities(
                width,
                height,
                refreshRate,
                metrics.densityDpi,
                currentModeId,
                currentSummary,
                originalSummary,
                originalModeId,
                canRequestWindowMode,
                canOpenSettings,
                restriction,
                modes,
                props);
    }

    public static void requestWindowMode(Activity activity, int modeId) {
        if (activity == null || Build.VERSION.SDK_INT < 23) {
            return;
        }
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        WindowManager.LayoutParams params = window.getAttributes();
        params.preferredDisplayModeId = modeId;
        window.setAttributes(params);
    }

    public static int getActiveHardwareModeId(Activity activity) {
        if (activity == null || Build.VERSION.SDK_INT < 23) {
            return -1;
        }
        WindowManager wm = activity.getWindowManager();
        if (wm == null || wm.getDefaultDisplay() == null) {
            return -1;
        }
        Display.Mode active = wm.getDefaultDisplay().getMode();
        return active != null ? active.getModeId() : -1;
    }

    public static boolean openSystemDisplaySettings(Activity activity) {
        if (activity == null) {
            return false;
        }
        Intent intent = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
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

    private static List<PropertyEntry> readDisplayProperties() {
        List<PropertyEntry> entries = new ArrayList<PropertyEntry>();
        for (int i = 0; i < INSPECTED_PROPERTIES.length; i++) {
            String key = INSPECTED_PROPERTIES[i];
            String value = readSystemProperty(key);
            if (value != null && value.length() > 0) {
                entries.add(new PropertyEntry(key, value));
            }
        }
        return entries;
    }

    private static String readSystemProperty(String key) {
        try {
            Class<?> systemProps = Class.forName("android.os.SystemProperties");
            Method getMethod = systemProps.getMethod("get", String.class, String.class);
            Object result = getMethod.invoke(null, key, "");
            return result != null ? String.valueOf(result).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }
}
