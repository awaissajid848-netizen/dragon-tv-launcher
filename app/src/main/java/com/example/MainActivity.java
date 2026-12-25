package com.example;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 16:9 widescreen pure-black television HOME launcher dedicated to SmartTube,
 * USB File Manager, 7-port TV input Sources (HDMI 1-3, VGA, AV 1-3),
 * real display mode inspection, and safe RAM boost/cleanup.
 * Zero background services, zero polling timers, zero third-party SDKs.
 */
public class MainActivity extends Activity {

    private static final int[] SOURCE_BUTTON_IDS = new int[] {
            R.id.btn_src_hdmi1,
            R.id.btn_src_hdmi2,
            R.id.btn_src_hdmi3,
            R.id.btn_src_vga,
            R.id.btn_src_av1,
            R.id.btn_src_av2,
            R.id.btn_src_av3
    };

    private View btnSmartTube;
    private View btnFileManager;
    private PlayTriangleView iconSmartTube;
    private View statusDot;
    private TextView tvSmartTubeStatus;
    private TextView tvSmartTubeHint;
    private TextView tvOsBadge;
    private TextView tvCompatWarning;
    private TextView tvSystemInfo;
    private Button btnDisplaySettings;
    private Button btnBoost;
    private Button btnCleanup;
    private Button[] sourceButtons;

    private SmartTubeManager.SmartTubeStatus currentSmartTubeStatus;
    private String lastStatusMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnSmartTube = findViewById(R.id.btn_smarttube);
        btnFileManager = findViewById(R.id.btn_file_manager);
        iconSmartTube = (PlayTriangleView) findViewById(R.id.view_smarttube_icon);
        statusDot = findViewById(R.id.view_status_dot);
        tvSmartTubeStatus = (TextView) findViewById(R.id.tv_smarttube_status);
        tvSmartTubeHint = (TextView) findViewById(R.id.tv_smarttube_hint);
        tvOsBadge = (TextView) findViewById(R.id.tv_os_badge);
        tvCompatWarning = (TextView) findViewById(R.id.tv_compat_warning);
        tvSystemInfo = (TextView) findViewById(R.id.tv_system_info);
        btnDisplaySettings = (Button) findViewById(R.id.btn_display_settings);
        btnBoost = (Button) findViewById(R.id.btn_boost);
        btnCleanup = (Button) findViewById(R.id.btn_cleanup);

        tvOsBadge.setText("16:9  •  API " + Build.VERSION.SDK_INT);

        btnSmartTube.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onSmartTubePressed();
            }
        });

        btnSmartTube.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showPackageConfigDialog();
                return true;
            }
        });

        btnFileManager.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openFileManager();
            }
        });

        btnDisplaySettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDisplaySettings();
            }
        });

        btnBoost.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runTurboBoost();
            }
        });

        btnCleanup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCleanupScreen();
            }
        });

        bindSourceButtons();
        btnSmartTube.requestFocus();
    }

    private void bindSourceButtons() {
        sourceButtons = new Button[SOURCE_BUTTON_IDS.length];
        for (int i = 0; i < SOURCE_BUTTON_IDS.length && i < TvSourceManager.DEFAULT_SOURCES.length; i++) {
            final TvSourceManager.SourceDef def = TvSourceManager.DEFAULT_SOURCES[i];
            Button btn = (Button) findViewById(SOURCE_BUTTON_IDS[i]);
            sourceButtons[i] = btn;
            if (btn == null) {
                continue;
            }
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onSourceSelected(def);
                }
            });
            btn.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showSourceBindDialog(def);
                    return true;
                }
            });
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        lastStatusMessage = null;
        if (btnSmartTube != null) {
            btnSmartTube.requestFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAllState();
        if (getCurrentFocus() == null && btnSmartTube != null) {
            btnSmartTube.requestFocus();
        }
    }

    private void refreshAllState() {
        refreshSourceSelectionHighlight();
        refreshSmartTubeState();
        refreshSystemInfo();
    }

    private void refreshSourceSelectionHighlight() {
        if (sourceButtons == null) {
            return;
        }
        String lastId = TvSourceManager.getLastSelectedSource(this);
        for (int i = 0; i < sourceButtons.length && i < TvSourceManager.DEFAULT_SOURCES.length; i++) {
            Button btn = sourceButtons[i];
            TvSourceManager.SourceDef def = TvSourceManager.DEFAULT_SOURCES[i];
            if (btn == null) {
                continue;
            }
            boolean isLast = def.id.equals(lastId);
            btn.setSelected(isLast);
            String customPkg = TvSourceManager.getCustomSourcePackage(this, def.id);
            String prefix = isLast ? "●  " : "○  ";
            String suffix = (customPkg.length() > 0) ? " *" : "";
            btn.setText(prefix + def.label + suffix);
        }
    }

    private void refreshSmartTubeState() {
        currentSmartTubeStatus = SmartTubeManager.detectStatus(this);
        if (currentSmartTubeStatus.installed && currentSmartTubeStatus.hasLaunchIntent) {
            iconSmartTube.setBadgeColor(0xFFE53935);
            statusDot.setBackgroundResource(R.drawable.dot_status_ok);
            String label = currentSmartTubeStatus.packageName;
            if (currentSmartTubeStatus.versionName != null
                    && currentSmartTubeStatus.versionName.length() > 0) {
                label = "v" + currentSmartTubeStatus.versionName + "  •  Ready";
            }
            tvSmartTubeStatus.setText(label);
            tvSmartTubeHint.setText(R.string.smarttube_ready_hint);
        } else if (currentSmartTubeStatus.installed) {
            iconSmartTube.setBadgeColor(0xFF7A2828);
            statusDot.setBackgroundResource(R.drawable.dot_status_warn);
            tvSmartTubeStatus.setText(R.string.smarttube_no_launch_intent);
            tvSmartTubeHint.setText(currentSmartTubeStatus.packageName);
        } else {
            iconSmartTube.setBadgeColor(0xFF4A4A56);
            statusDot.setBackgroundResource(R.drawable.dot_status_warn);
            tvSmartTubeStatus.setText(R.string.smarttube_missing_title);
            tvSmartTubeHint.setText(R.string.smarttube_missing_hint);
        }

        if (lastStatusMessage != null && lastStatusMessage.length() > 0) {
            tvCompatWarning.setVisibility(View.VISIBLE);
            tvCompatWarning.setText(lastStatusMessage);
        } else if (currentSmartTubeStatus.isOsBelowSmartTubeMin) {
            tvCompatWarning.setVisibility(View.VISIBLE);
            tvCompatWarning.setText(
                    "Android " + Build.VERSION.RELEASE
                            + " (API " + Build.VERSION.SDK_INT
                            + ") — SmartTube requires Android 4.2+ (API 17+)");
        } else {
            tvCompatWarning.setVisibility(View.GONE);
        }
    }

    private void refreshSystemInfo() {
        SystemInfoManager.SystemSnapshot snap = SystemInfoManager.captureSnapshot(this);
        String line = snap.resolution
                + "   •   " + snap.androidVersion
                + "   •   " + snap.ramStatus
                + "   •   " + snap.networkStatus;
        tvSystemInfo.setText(line);
    }

    private void onSmartTubePressed() {
        lastStatusMessage = null;
        if (currentSmartTubeStatus == null) {
            currentSmartTubeStatus = SmartTubeManager.detectStatus(this);
        }
        if (!currentSmartTubeStatus.installed) {
            showMenuOrMissingInfo();
            return;
        }
        SmartTubeManager.LaunchResult result = SmartTubeManager.launchSmartTube(
                this, currentSmartTubeStatus);
        if (!result.launched) {
            lastStatusMessage = getString(
                    R.string.smarttube_launch_failed,
                    result.errorMessage != null ? result.errorMessage : "Unknown error");
            refreshSmartTubeState();
        }
    }

    private void onSourceSelected(final TvSourceManager.SourceDef source) {
        TvSourceManager.SwitchResult result = TvSourceManager.switchSource(this, source);
        refreshSourceSelectionHighlight();
        if (result.launched) {
            Toast.makeText(this, result.detail, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(getString(R.string.source_unavailable_title, source.label))
                .setMessage(result.detail)
                .setPositiveButton(R.string.source_bind_button, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showSourceBindDialog(source);
                    }
                })
                .setNeutralButton(R.string.action_open_system_settings, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        TvSourceManager.openSystemSettings(MainActivity.this);
                    }
                })
                .setNegativeButton(R.string.action_close, null)
                .show();
    }

    private void showSourceBindDialog(final TvSourceManager.SourceDef source) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(getResources().getColor(R.color.tv_text_primary));
        input.setHintTextColor(getResources().getColor(R.color.tv_text_muted));
        input.setHint(R.string.source_bind_hint);
        String current = TvSourceManager.getCustomSourcePackage(this, source.id);
        input.setText(current);
        input.setSelection(current.length());

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dpToPx(20);
        container.setPadding(pad, dpToPx(12), pad, dpToPx(4));
        container.addView(input);

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(getString(R.string.source_bind_title, source.label))
                .setMessage(R.string.source_bind_hint)
                .setView(container)
                .setPositiveButton(R.string.action_save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String pkg = input.getText() != null ? input.getText().toString().trim() : "";
                        TvSourceManager.setCustomSourcePackage(MainActivity.this, source.id, pkg);
                        refreshSourceSelectionHighlight();
                        String msg = pkg.length() > 0
                                ? getString(R.string.source_bind_saved, source.label, pkg)
                                : getString(R.string.source_bind_cleared, source.label);
                        Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton(R.string.action_reset_default, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        TvSourceManager.setCustomSourcePackage(MainActivity.this, source.id, "");
                        refreshSourceSelectionHighlight();
                        Toast.makeText(
                                MainActivity.this,
                                getString(R.string.source_bind_cleared, source.label),
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void runTurboBoost() {
        BoostManager.BoostResult result = BoostManager.boostMemory(this);
        refreshSystemInfo();
        String msg = getString(
                R.string.boost_result_message,
                result.packagesRequested,
                result.reclaimedMb,
                result.freeAfterMb);
        lastStatusMessage = msg;
        refreshSmartTubeState();
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private void showMenuOrMissingInfo() {
        StringBuilder msg = new StringBuilder();
        msg.append("Checked package: ").append(currentSmartTubeStatus.packageName).append("\n");
        msg.append(currentSmartTubeStatus.isCustomOverride
                ? "Mode: Custom package override\n\n"
                : "Mode: Automatic scan of known SmartTube packages\n\n");
        if (currentSmartTubeStatus.isOsBelowSmartTubeMin) {
            msg.append("Compatibility warning:\n")
                    .append("This TV reports Android ").append(Build.VERSION.RELEASE)
                    .append(" (API ").append(Build.VERSION.SDK_INT)
                    .append("). SmartTube requires Android 4.2 (API 17) or newer.");
        } else {
            msg.append("Install a compatible SmartTube APK (via USB File Manager) or configure a custom package ID.");
        }

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.smarttube_missing_title)
                .setMessage(msg.toString())
                .setPositiveButton(R.string.fm_tile_title, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openFileManager();
                    }
                })
                .setNeutralButton(R.string.action_configure_pkg, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showPackageConfigDialog();
                    }
                })
                .setNegativeButton(R.string.action_close, null)
                .show();
    }

    private void showMainMenuDialog() {
        CharSequence[] items = new CharSequence[] {
                getString(R.string.fm_screen_title),
                getString(R.string.menu_turbo_boost),
                getString(R.string.menu_display_modes),
                getString(R.string.menu_system_cleanup),
                getString(R.string.menu_smarttube_pkg),
                getString(R.string.menu_compat_report),
                getString(R.string.menu_default_launcher),
                getString(R.string.menu_refresh_info)
        };

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.menu_title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        switch (which) {
                            case 0:
                                openFileManager();
                                break;
                            case 1:
                                runTurboBoost();
                                break;
                            case 2:
                                openDisplaySettings();
                                break;
                            case 3:
                                openCleanupScreen();
                                break;
                            case 4:
                                showPackageConfigDialog();
                                break;
                            case 5:
                                showCompatibilityDialog();
                                break;
                            case 6:
                                openDefaultLauncherSettings();
                                break;
                            case 7:
                                lastStatusMessage = null;
                                refreshAllState();
                                break;
                            default:
                                break;
                        }
                    }
                })
                .setNegativeButton(R.string.action_close, null)
                .show();
    }

    private void showPackageConfigDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(getResources().getColor(R.color.tv_text_primary));
        input.setHintTextColor(getResources().getColor(R.color.tv_text_muted));
        input.setHint(R.string.pkg_dialog_hint);
        String current = SmartTubeManager.getConfiguredPackage(this);
        input.setText(current);
        input.setSelection(current.length());

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dpToPx(20);
        container.setPadding(pad, dpToPx(12), pad, dpToPx(4));
        container.addView(input);

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.pkg_dialog_title)
                .setMessage(R.string.pkg_dialog_hint)
                .setView(container)
                .setPositiveButton(R.string.action_save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String pkg = input.getText() != null ? input.getText().toString().trim() : "";
                        SmartTubeManager.setConfiguredPackage(MainActivity.this, pkg);
                        lastStatusMessage = null;
                        refreshSmartTubeState();
                        String feedback = pkg.length() > 0
                                ? getString(R.string.pkg_saved_custom, pkg)
                                : getString(R.string.pkg_saved_auto);
                        Toast.makeText(MainActivity.this, feedback, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton(R.string.action_reset_default, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        SmartTubeManager.setConfiguredPackage(MainActivity.this, "");
                        lastStatusMessage = null;
                        refreshSmartTubeState();
                        Toast.makeText(MainActivity.this, R.string.pkg_saved_auto, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showCompatibilityDialog() {
        String report = SmartTubeManager.buildCompatibilityReport(this);
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.compat_dialog_title)
                .setMessage(report)
                .setPositiveButton(R.string.action_close, null)
                .show();
    }

    private void openFileManager() {
        Intent intent = new Intent(this, FileManagerActivity.class);
        startActivity(intent);
    }

    private void openDisplaySettings() {
        Intent intent = new Intent(this, DisplaySettingsActivity.class);
        startActivity(intent);
    }

    private void openCleanupScreen() {
        Intent intent = new Intent(this, CleanupActivity.class);
        startActivity(intent);
    }

    private void openDefaultLauncherSettings() {
        Intent intent = new Intent(Build.VERSION.SDK_INT >= 21
                ? Settings.ACTION_HOME_SETTINGS
                : Settings.ACTION_SETTINGS);
        if (intent.resolveActivity(getPackageManager()) != null) {
            try {
                startActivity(intent);
                return;
            } catch (RuntimeException ignored) {
                // Fall through to notice.
            }
        }
        Toast.makeText(this, R.string.default_launcher_unavailable, Toast.LENGTH_LONG).show();
    }

    private boolean isDefaultHomeLauncher() {
        Intent homeIntent = new Intent(Intent.ACTION_MAIN);
        homeIntent.addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(
                homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
        return info != null
                && info.activityInfo != null
                && getPackageName().equals(info.activityInfo.packageName);
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showMainMenuDialog();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK && isDefaultHomeLauncher()) {
            if (btnSmartTube != null && !btnSmartTube.hasFocus()) {
                btnSmartTube.requestFocus();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
