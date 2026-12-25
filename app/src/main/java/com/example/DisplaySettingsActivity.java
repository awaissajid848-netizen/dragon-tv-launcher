package com.example;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Displays real hardware output modes and allows only officially supported
 * mode changes. Verifies hardware state after any change request.
 */
public class DisplaySettingsActivity extends Activity {

    private TextView tvActive;
    private TextView tvOriginal;
    private TextView tvStatusBanner;
    private LinearLayout containerModes;
    private TextView tvPropsHeader;
    private TextView tvProps;
    private Button btnBack;
    private Button btnRefresh;
    private Button btnRestoreOriginal;
    private Button btnOpenSystemDisplay;
    private Button btnAdbInfo;

    private TvDisplayManager.DisplayCapabilities capabilities;
    private Runnable pendingVerifyRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_display_settings);

        tvActive = (TextView) findViewById(R.id.tv_display_active);
        tvOriginal = (TextView) findViewById(R.id.tv_display_original);
        tvStatusBanner = (TextView) findViewById(R.id.tv_display_status_banner);
        containerModes = (LinearLayout) findViewById(R.id.container_display_modes);
        tvPropsHeader = (TextView) findViewById(R.id.tv_props_header);
        tvProps = (TextView) findViewById(R.id.tv_display_props);
        btnBack = (Button) findViewById(R.id.btn_display_back);
        btnRefresh = (Button) findViewById(R.id.btn_display_refresh);
        btnRestoreOriginal = (Button) findViewById(R.id.btn_restore_original);
        btnOpenSystemDisplay = (Button) findViewById(R.id.btn_open_system_display);
        btnAdbInfo = (Button) findViewById(R.id.btn_adb_info);

        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadCapabilities();
            }
        });

        btnRestoreOriginal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRestoreOriginalClicked();
            }
        });

        btnOpenSystemDisplay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean opened = TvDisplayManager.openSystemDisplaySettings(DisplaySettingsActivity.this);
                if (!opened) {
                    Toast.makeText(
                            DisplaySettingsActivity.this,
                            R.string.display_settings_unavailable,
                            Toast.LENGTH_LONG).show();
                }
            }
        });

        btnAdbInfo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAdbInfoDialog();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadCapabilities();
        if (getCurrentFocus() == null && btnBack != null) {
            btnBack.requestFocus();
        }
    }

    @Override
    protected void onPause() {
        cancelPendingVerification();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        cancelPendingVerification();
        super.onDestroy();
    }

    private void cancelPendingVerification() {
        if (pendingVerifyRunnable != null && containerModes != null) {
            containerModes.removeCallbacks(pendingVerifyRunnable);
            pendingVerifyRunnable = null;
        }
    }

    private void loadCapabilities() {
        capabilities = TvDisplayManager.inspectCapabilities(this);
        tvActive.setText(capabilities.currentSummary
                + "  •  " + capabilities.densityDpi + " dpi");
        tvOriginal.setText(getString(R.string.display_original_label, capabilities.originalSummary));
        tvStatusBanner.setText(capabilities.restrictionMessage);
        tvStatusBanner.setTextColor(getResources().getColor(
                capabilities.canRequestWindowMode ? R.color.tv_text_secondary : R.color.tv_status_warn));

        populateModeRows(capabilities.supportedModes);
        populateSystemProperties(capabilities.systemProperties);

        btnOpenSystemDisplay.setEnabled(capabilities.canOpenSystemSettings);
        btnOpenSystemDisplay.setAlpha(capabilities.canOpenSystemSettings ? 1.0f : 0.5f);
    }

    private void populateModeRows(List<TvDisplayManager.DisplayModeInfo> modes) {
        containerModes.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < modes.size(); i++) {
            final TvDisplayManager.DisplayModeInfo mode = modes.get(i);
            View row = inflater.inflate(R.layout.item_display_mode, containerModes, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                lp.topMargin = Math.round(8f * getResources().getDisplayMetrics().density);
            }
            row.setLayoutParams(lp);

            TextView tvLabel = (TextView) row.findViewById(R.id.tv_mode_label);
            TextView tvNote = (TextView) row.findViewById(R.id.tv_mode_note);
            TextView tvBadge = (TextView) row.findViewById(R.id.tv_mode_badge);

            tvLabel.setText(mode.label);
            tvNote.setText(mode.isSwitchable
                    ? R.string.display_mode_window_note
                    : R.string.display_mode_readonly_note);
            tvBadge.setVisibility(mode.isCurrent ? View.VISIBLE : View.GONE);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onModeSelected(mode);
                }
            });

            containerModes.addView(row);
        }
    }

    private void populateSystemProperties(List<TvDisplayManager.PropertyEntry> props) {
        if (props == null || props.isEmpty()) {
            tvPropsHeader.setVisibility(View.GONE);
            tvProps.setVisibility(View.GONE);
            return;
        }
        tvPropsHeader.setVisibility(View.VISIBLE);
        tvProps.setVisibility(View.VISIBLE);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < props.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(props.get(i).key).append(" = ").append(props.get(i).value);
        }
        tvProps.setText(sb.toString());
    }

    private void onModeSelected(final TvDisplayManager.DisplayModeInfo mode) {
        if (!mode.isSwitchable || Build.VERSION.SDK_INT < 23) {
            String reason = capabilities != null
                    ? capabilities.restrictionMessage
                    : getString(R.string.display_no_native_switch);
            Toast.makeText(
                    this,
                    getString(R.string.display_apply_unsupported, reason),
                    Toast.LENGTH_LONG).show();
            return;
        }

        cancelPendingVerification();
        TvDisplayManager.requestWindowMode(this, mode.id);

        pendingVerifyRunnable = new Runnable() {
            @Override
            public void run() {
                pendingVerifyRunnable = null;
                if (isFinishing()) {
                    return;
                }
                int activeId = TvDisplayManager.getActiveHardwareModeId(DisplaySettingsActivity.this);
                loadCapabilities();
                if (activeId == mode.id) {
                    Toast.makeText(
                            DisplaySettingsActivity.this,
                            getString(R.string.display_applied_verified, mode.label),
                            Toast.LENGTH_LONG).show();
                } else {
                    String activeSummary = capabilities != null ? capabilities.currentSummary : "unknown";
                    Toast.makeText(
                            DisplaySettingsActivity.this,
                            getString(R.string.display_apply_unverified, mode.label, activeSummary),
                            Toast.LENGTH_LONG).show();
                }
            }
        };
        containerModes.postDelayed(pendingVerifyRunnable, 450L);
    }

    private void onRestoreOriginalClicked() {
        if (Build.VERSION.SDK_INT < 23) {
            Toast.makeText(
                    this,
                    getString(R.string.display_apply_unsupported,
                            getString(R.string.display_no_native_switch)),
                    Toast.LENGTH_LONG).show();
            return;
        }
        cancelPendingVerification();
        TvDisplayManager.requestWindowMode(this, 0);
        pendingVerifyRunnable = new Runnable() {
            @Override
            public void run() {
                pendingVerifyRunnable = null;
                if (isFinishing()) {
                    return;
                }
                loadCapabilities();
                String active = capabilities != null ? capabilities.currentSummary : "default";
                Toast.makeText(
                        DisplaySettingsActivity.this,
                        getString(R.string.display_restore_done, active),
                        Toast.LENGTH_LONG).show();
            }
        };
        containerModes.postDelayed(pendingVerifyRunnable, 450L);
    }

    private void showAdbInfoDialog() {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.display_adb_dialog_title)
                .setMessage(R.string.display_adb_dialog_body)
                .setPositiveButton(R.string.action_close, null)
                .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showAdbInfoDialog();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
