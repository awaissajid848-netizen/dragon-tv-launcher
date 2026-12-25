package com.example;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Manages TV input sources (HDMI 1-3, VGA, AV 1-3).
 * Uses real Android TvInputManager (API 21+), installed TV source intents,
 * or user-configured package bindings. Never simulates source switches.
 */
public final class TvSourceManager {

    private static final String PREF_KEY_PREFIX = "source_pkg_";
    private static final String PREF_LAST_SOURCE = "last_selected_source";

    private static final String[] KNOWN_TV_INPUT_ACTIONS = new String[] {
            "com.android.tv.action.VIEW_INPUTS",
            "android.intent.action.TV_INPUT",
            "com.mstar.tv.intent.action.CHANGE_INPUT_SOURCE",
            "com.droidlogic.tv.action.CHANGE_INPUT_SOURCE",
            "com.realtek.tv.action.SELECT_INPUT"
    };

    private static final String[] KNOWN_TV_PACKAGES = new String[] {
            "com.android.tv",
            "com.google.android.tv",
            "com.mstar.tv.tvplayer.ui",
            "com.droidlogic.tvinput",
            "com.hisilicon.tvui",
            "com.tcl.tv",
            "com.sony.dtv.tvx",
            "com.mediatek.wwtv.tvcenter"
    };

    private TvSourceManager() {
    }

    public static final class SourceDef {
        public final String id;
        public final String label;
        public final String shortTag;
        public final String matchHint;
        public final int indexNumber;

        public SourceDef(String id, String label, String shortTag, String matchHint, int indexNumber) {
            this.id = id;
            this.label = label;
            this.shortTag = shortTag;
            this.matchHint = matchHint;
            this.indexNumber = indexNumber;
        }
    }

    public static final class SwitchResult {
        public final boolean launched;
        public final String detail;

        public SwitchResult(boolean launched, String detail) {
            this.launched = launched;
            this.detail = detail;
        }
    }

    public static final SourceDef[] DEFAULT_SOURCES = new SourceDef[] {
            new SourceDef("hdmi1", "HDMI 1", "HD1", "hdmi", 1),
            new SourceDef("hdmi2", "HDMI 2", "HD2", "hdmi", 2),
            new SourceDef("hdmi3", "HDMI 3", "HD3", "hdmi", 3),
            new SourceDef("vga", "VGA", "VGA", "vga", 1),
            new SourceDef("av1", "AV 1", "AV1", "av", 1),
            new SourceDef("av2", "AV 2", "AV2", "av", 2),
            new SourceDef("av3", "AV 3", "AV3", "av", 3)
    };

    public static SourceDef findSourceById(String sourceId) {
        if (sourceId == null) {
            return null;
        }
        for (int i = 0; i < DEFAULT_SOURCES.length; i++) {
            if (DEFAULT_SOURCES[i].id.equalsIgnoreCase(sourceId)) {
                return DEFAULT_SOURCES[i];
            }
        }
        return null;
    }

    public static String getCustomSourcePackage(Context context, String sourceId) {
        SharedPreferences prefs = context.getSharedPreferences(
                SmartTubeManager.PREFS_NAME, Context.MODE_PRIVATE);
        String val = prefs.getString(PREF_KEY_PREFIX + sourceId, "");
        return val == null ? "" : val.trim();
    }

    public static void setCustomSourcePackage(Context context, String sourceId, String packageName) {
        SharedPreferences prefs = context.getSharedPreferences(
                SmartTubeManager.PREFS_NAME, Context.MODE_PRIVATE);
        String val = packageName == null ? "" : packageName.trim();
        prefs.edit().putString(PREF_KEY_PREFIX + sourceId, val).commit();
    }

    public static String getLastSelectedSource(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                SmartTubeManager.PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(PREF_LAST_SOURCE, "");
    }

    private static void saveLastSelectedSource(Context context, String sourceId) {
        SharedPreferences prefs = context.getSharedPreferences(
                SmartTubeManager.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(PREF_LAST_SOURCE, sourceId).commit();
    }

    public static boolean matchesSourceInputText(SourceDef def, String rawInputLabel) {
        if (def == null || rawInputLabel == null) {
            return false;
        }
        String lower = rawInputLabel.toLowerCase(Locale.US);
        if ("hdmi".equals(def.matchHint)) {
            return lower.contains("hdmi") && lower.contains(String.valueOf(def.indexNumber));
        }
        if ("vga".equals(def.matchHint)) {
            return lower.contains("vga") || lower.contains("pc") || lower.contains("d-sub");
        }
        if ("av".equals(def.matchHint)) {
            boolean isAvType = lower.contains("av") || lower.contains("composite") || lower.contains("cvbs");
            return isAvType && (lower.contains(String.valueOf(def.indexNumber)) || def.indexNumber == 1);
        }
        return false;
    }

    /**
     * Attempts genuine hardware input switching in strict order:
     * 1) User-bound package override for this source.
     * 2) Android TV Input Framework (API 21+) matching hardware input ID.
     * 3) Known TV source selector intents.
     * 4) Installed vendor TV player package.
     * Never reports success unless Android actually launched an input handler.
     */
    public static SwitchResult switchSource(Activity activity, SourceDef source) {
        if (activity == null || source == null) {
            return new SwitchResult(false, "Invalid source selection.");
        }
        PackageManager pm = activity.getPackageManager();

        // 1. Custom package bound by user for this specific port
        String customPkg = getCustomSourcePackage(activity, source.id);
        if (!TextUtils.isEmpty(customPkg)) {
            Intent customIntent = pm.getLaunchIntentForPackage(customPkg);
            if (customIntent != null && tryStart(activity, customIntent)) {
                saveLastSelectedSource(activity, source.id);
                return new SwitchResult(true, "Opened " + customPkg + " for " + source.label);
            }
            return new SwitchResult(
                    false,
                    "Bound package \"" + customPkg + "\" could not be launched for " + source.label + ".");
        }

        // 2. Android TV Input Framework (API 21+)
        if (Build.VERSION.SDK_INT >= 21) {
            String matchedInputId = findHardwareTvInputId(activity, source);
            if (matchedInputId != null) {
                Uri passthroughUri = TvContract.buildChannelUriForPassthroughInput(matchedInputId);
                Intent tvIntent = new Intent(Intent.ACTION_VIEW, passthroughUri);
                if (tvIntent.resolveActivity(pm) != null && tryStart(activity, tvIntent)) {
                    saveLastSelectedSource(activity, source.id);
                    return new SwitchResult(true, "Switched via TV Input Framework to " + source.label);
                }
            }
        }

        // 3. Standard / OEM TV source intents
        for (int i = 0; i < KNOWN_TV_INPUT_ACTIONS.length; i++) {
            Intent actionIntent = new Intent(KNOWN_TV_INPUT_ACTIONS[i]);
            actionIntent.putExtra("input_source", source.label);
            actionIntent.putExtra("source_id", source.id);
            if (actionIntent.resolveActivity(pm) != null && tryStart(activity, actionIntent)) {
                saveLastSelectedSource(activity, source.id);
                return new SwitchResult(true, "Opened TV input picker for " + source.label);
            }
        }

        // 4. Vendor TV player app if installed
        for (int i = 0; i < KNOWN_TV_PACKAGES.length; i++) {
            Intent vendorIntent = pm.getLaunchIntentForPackage(KNOWN_TV_PACKAGES[i]);
            if (vendorIntent != null && tryStart(activity, vendorIntent)) {
                saveLastSelectedSource(activity, source.id);
                return new SwitchResult(
                        true,
                        "Opened " + KNOWN_TV_PACKAGES[i] + " — select " + source.label + " inside TV app.");
            }
        }

        // 5. Honest failure — firmware exposes no direct source API
        return new SwitchResult(
                false,
                source.label + " cannot be switched directly because this TV firmware "
                        + "(Android " + Build.VERSION.RELEASE + ") does not expose an HDMI/VGA/AV "
                        + "input API to third-party launchers.\n\n"
                        + "Options:\n"
                        + "• Use the physical SOURCE / INPUT button on your TV remote.\n"
                        + "• Long-press OK on " + source.label + " to bind your TV's built-in Source app.");
    }

    public static List<String> describeAvailableHardwareInputs(Context context) {
        List<String> list = new ArrayList<String>();
        if (Build.VERSION.SDK_INT < 21) {
            return list;
        }
        try {
            TvInputManager tim = (TvInputManager) context.getSystemService(Context.TV_INPUT_SERVICE);
            if (tim == null) {
                return list;
            }
            List<TvInputInfo> infos = tim.getTvInputList();
            if (infos == null) {
                return list;
            }
            for (int i = 0; i < infos.size(); i++) {
                TvInputInfo info = infos.get(i);
                if (info != null) {
                    CharSequence label = info.loadLabel(context);
                    list.add((label != null ? label.toString() : info.getId()) + " (" + info.getId() + ")");
                }
            }
        } catch (RuntimeException ignored) {
            // Device does not support TvInputManager.
        }
        return list;
    }

    private static String findHardwareTvInputId(Context context, SourceDef source) {
        if (Build.VERSION.SDK_INT < 21) {
            return null;
        }
        try {
            TvInputManager tim = (TvInputManager) context.getSystemService(Context.TV_INPUT_SERVICE);
            if (tim == null) {
                return null;
            }
            List<TvInputInfo> infos = tim.getTvInputList();
            if (infos == null) {
                return null;
            }
            for (int i = 0; i < infos.size(); i++) {
                TvInputInfo info = infos.get(i);
                if (info == null || !info.isPassthroughInput()) {
                    continue;
                }
                CharSequence label = info.loadLabel(context);
                String combined = info.getId() + " " + (label != null ? label.toString() : "");
                if (matchesSourceInputText(source, combined)) {
                    return info.getId();
                }
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }

    public static boolean openSystemSettings(Activity activity) {
        Intent intent = new Intent(Settings.ACTION_SETTINGS);
        return intent.resolveActivity(activity.getPackageManager()) != null
                && tryStart(activity, intent);
    }

    private static boolean tryStart(Activity activity, Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (SecurityException e) {
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
