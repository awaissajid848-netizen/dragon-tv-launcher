package com.example;

import android.app.ActivityManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/**
 * Performs a single lightweight snapshot read of resolution, Android version,
 * available RAM, and network status. No background threads or polling timers.
 */
public final class SystemInfoManager {

    private static final long MB = 1024L * 1024L;

    private SystemInfoManager() {
    }

    public static final class SystemSnapshot {
        public final String resolution;
        public final String androidVersion;
        public final String ramStatus;
        public final String networkStatus;
        public final boolean isConnected;
        public final boolean isWifi;

        public SystemSnapshot(
                String resolution,
                String androidVersion,
                String ramStatus,
                String networkStatus,
                boolean isConnected,
                boolean isWifi) {
            this.resolution = resolution;
            this.androidVersion = androidVersion;
            this.ramStatus = ramStatus;
            this.networkStatus = networkStatus;
            this.isConnected = isConnected;
            this.isWifi = isWifi;
        }
    }

    public static SystemSnapshot captureSnapshot(Context context) {
        int[] res = TvDisplayManager.readDisplayResolution(context);
        String resolutionText = (res[0] > 0 && res[1] > 0)
                ? res[0] + "x" + res[1]
                : context.getString(R.string.sys_unknown);

        String androidVersion = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
        String ramText = readRamStatus(context);
        NetworkStatus net = readNetworkStatus(context);

        return new SystemSnapshot(
                resolutionText,
                androidVersion,
                ramText,
                net.label,
                net.connected,
                net.wifi);
    }

    private static String readRamStatus(Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return context.getString(R.string.sys_unknown);
        }
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        long freeMb = info.availMem / MB;
        long totalBytes = Build.VERSION.SDK_INT >= 16 ? info.totalMem : readMemTotalFromProc();
        if (totalBytes > 0L) {
            long totalMb = totalBytes / MB;
            return freeMb + " / " + totalMb + " MB free";
        }
        return freeMb + " MB free";
    }

    private static long readMemTotalFromProc() {
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader("/proc/meminfo"), 256);
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("MemTotal:")) {
                    String[] parts = line.trim().split("\\s+");
                    if (parts.length >= 2) {
                        long kb = Long.parseLong(parts[1]);
                        return kb * 1024L;
                    }
                }
            }
        } catch (IOException ignored) {
            return 0L;
        } catch (NumberFormatException ignored) {
            return 0L;
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    // Nothing to do.
                }
            }
        }
        return 0L;
    }

    private static final class NetworkStatus {
        final String label;
        final boolean connected;
        final boolean wifi;

        NetworkStatus(String label, boolean connected, boolean wifi) {
            this.label = label;
            this.connected = connected;
            this.wifi = wifi;
        }
    }

    @SuppressWarnings("deprecation")
    private static NetworkStatus readNetworkStatus(Context context) {
        ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return new NetworkStatus(context.getString(R.string.sys_unknown), false, false);
        }
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                Network active = cm.getActiveNetwork();
                if (active == null) {
                    return new NetworkStatus(context.getString(R.string.sys_network_offline), false, false);
                }
                NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                if (caps == null) {
                    return new NetworkStatus(context.getString(R.string.sys_network_offline), false, false);
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return new NetworkStatus(readWifiLabel(context), true, true);
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    return new NetworkStatus(context.getString(R.string.sys_ethernet_connected), true, false);
                }
                return new NetworkStatus(context.getString(R.string.sys_network_other), true, false);
            } else {
                NetworkInfo info = cm.getActiveNetworkInfo();
                if (info == null || !info.isConnected()) {
                    return new NetworkStatus(context.getString(R.string.sys_network_offline), false, false);
                }
                int type = info.getType();
                if (type == ConnectivityManager.TYPE_WIFI) {
                    return new NetworkStatus(readWifiLabel(context), true, true);
                }
                if (type == ConnectivityManager.TYPE_ETHERNET) {
                    return new NetworkStatus(context.getString(R.string.sys_ethernet_connected), true, false);
                }
                return new NetworkStatus(context.getString(R.string.sys_network_other), true, false);
            }
        } catch (SecurityException e) {
            return new NetworkStatus(context.getString(R.string.sys_unknown), false, false);
        } catch (RuntimeException e) {
            return new NetworkStatus(context.getString(R.string.sys_unknown), false, false);
        }
    }

    @SuppressWarnings("deprecation")
    private static String readWifiLabel(Context context) {
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) {
                WifiInfo wifiInfo = wm.getConnectionInfo();
                if (wifiInfo != null) {
                    String ssid = wifiInfo.getSSID();
                    if (ssid != null) {
                        ssid = ssid.replace("\"", "").trim();
                        if (ssid.length() > 0 && !"<unknown ssid>".equalsIgnoreCase(ssid)
                                && !"0x".equalsIgnoreCase(ssid)) {
                            return context.getString(R.string.sys_wifi_ssid, ssid);
                        }
                    }
                }
            }
        } catch (SecurityException ignored) {
            // Fall through to generic connected label.
        } catch (RuntimeException ignored) {
            // Fall through to generic connected label.
        }
        return context.getString(R.string.sys_wifi_connected);
    }
}
