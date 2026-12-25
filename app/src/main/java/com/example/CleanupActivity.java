package com.example;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;

/**
 * Safe non-root application inspector and cleanup assistant.
 * Uses a native ListView with ViewHolder pattern for minimal RAM footprint on API 14 TVs.
 */
public class CleanupActivity extends Activity {

    private static final int TAB_OPTIONAL = 0;
    private static final int TAB_SYSTEM = 1;
    private static final int TAB_PROTECTED = 2;

    private Button btnBack;
    private Button btnRestoreGuide;
    private Button tabOptional;
    private Button tabSystem;
    private Button tabProtected;
    private ListView listView;
    private TextView tvEmpty;

    private CleanupManager.ScanResult scanResult;
    private int activeTab = TAB_OPTIONAL;
    private AppListAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cleanup);

        btnBack = (Button) findViewById(R.id.btn_cleanup_back);
        btnRestoreGuide = (Button) findViewById(R.id.btn_restore_guide);
        tabOptional = (Button) findViewById(R.id.tab_optional);
        tabSystem = (Button) findViewById(R.id.tab_system);
        tabProtected = (Button) findViewById(R.id.tab_protected);
        listView = (ListView) findViewById(R.id.list_cleanup_apps);
        tvEmpty = (TextView) findViewById(R.id.tv_cleanup_empty);

        adapter = new AppListAdapter(LayoutInflater.from(this));
        listView.setAdapter(adapter);
        listView.setItemsCanFocus(false);

        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnRestoreGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRestoreGuideDialog();
            }
        });

        tabOptional.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_OPTIONAL);
            }
        });

        tabSystem.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_SYSTEM);
            }
        });

        tabProtected.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_PROTECTED);
            }
        });

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                CleanupManager.AppEntry entry = adapter.getItem(position);
                if (entry != null) {
                    showAppDetailDialog(entry);
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        rescanApps();
        if (getCurrentFocus() == null && tabOptional != null) {
            tabOptional.requestFocus();
        }
    }

    private void rescanApps() {
        scanResult = CleanupManager.scanInstalledApps(this);
        tabOptional.setText(getString(R.string.cleanup_tab_optional, scanResult.optionalUserApps.size()));
        tabSystem.setText(getString(R.string.cleanup_tab_system, scanResult.optionalSystemApps.size()));
        tabProtected.setText(getString(R.string.cleanup_tab_protected, scanResult.protectedApps.size()));
        selectTab(activeTab);
    }

    private void selectTab(int tab) {
        activeTab = tab;
        tabOptional.setSelected(tab == TAB_OPTIONAL);
        tabSystem.setSelected(tab == TAB_SYSTEM);
        tabProtected.setSelected(tab == TAB_PROTECTED);

        List<CleanupManager.AppEntry> entries;
        if (scanResult == null) {
            entries = Collections.emptyList();
        } else if (tab == TAB_SYSTEM) {
            entries = scanResult.optionalSystemApps;
        } else if (tab == TAB_PROTECTED) {
            entries = scanResult.protectedApps;
        } else {
            entries = scanResult.optionalUserApps;
        }

        adapter.setItems(entries);
        if (entries.isEmpty()) {
            listView.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            tvEmpty.setVisibility(View.GONE);
            listView.setVisibility(View.VISIBLE);
        }
    }

    private void showAppDetailDialog(final CleanupManager.AppEntry entry) {
        StringBuilder msg = new StringBuilder();
        msg.append("Package: ").append(entry.packageName).append("\n");
        msg.append("State: ").append(entry.isEnabled ? "Enabled" : "Disabled").append("\n\n");
        msg.append(entry.impactDescription);

        AlertDialog.Builder builder = new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(entry.label)
                .setMessage(msg.toString())
                .setNegativeButton(R.string.action_close, null);

        if (entry.category != CleanupManager.CATEGORY_PROTECTED) {
            builder.setPositiveButton(R.string.action_app_info, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    if (!CleanupManager.openAppInfoSettings(CleanupActivity.this, entry.packageName)) {
                        Toast.makeText(
                                CleanupActivity.this,
                                R.string.cleanup_app_info_unavailable,
                                Toast.LENGTH_LONG).show();
                    }
                }
            });

            if (entry.category == CleanupManager.CATEGORY_USER_OPTIONAL) {
                builder.setNeutralButton(R.string.action_uninstall, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        confirmUninstall(entry);
                    }
                });
            }
        }

        builder.show();
    }

    private void confirmUninstall(final CleanupManager.AppEntry entry) {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.cleanup_confirm_title)
                .setMessage(getString(R.string.cleanup_uninstall_confirm, entry.label, entry.packageName))
                .setPositiveButton(R.string.action_uninstall, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (!CleanupManager.openUninstallDialog(CleanupActivity.this, entry.packageName)) {
                            Toast.makeText(
                                    CleanupActivity.this,
                                    R.string.cleanup_uninstall_unavailable,
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showRestoreGuideDialog() {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(R.string.cleanup_restore_title)
                .setMessage(R.string.cleanup_restore_body)
                .setPositiveButton(R.string.action_close, null)
                .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showRestoreGuideDialog();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private final class AppListAdapter extends BaseAdapter {
        private final LayoutInflater inflater;
        private List<CleanupManager.AppEntry> items = Collections.emptyList();

        AppListAdapter(LayoutInflater inflater) {
            this.inflater = inflater;
        }

        void setItems(List<CleanupManager.AppEntry> newItems) {
            this.items = newItems != null ? newItems : Collections.<CleanupManager.AppEntry>emptyList();
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public CleanupManager.AppEntry getItem(int position) {
            return (position >= 0 && position < items.size()) ? items.get(position) : null;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder holder;
            if (convertView == null) {
                convertView = inflater.inflate(R.layout.item_cleanup_app, parent, false);
                holder = new ViewHolder();
                holder.label = (TextView) convertView.findViewById(R.id.tv_app_label);
                holder.pkg = (TextView) convertView.findViewById(R.id.tv_app_package);
                holder.badge = (TextView) convertView.findViewById(R.id.tv_app_badge);
                convertView.setTag(holder);
            } else {
                holder = (ViewHolder) convertView.getTag();
            }

            CleanupManager.AppEntry entry = items.get(position);
            holder.label.setText(entry.label);
            holder.pkg.setText(entry.packageName);

            if (!entry.isEnabled) {
                holder.badge.setText(R.string.cleanup_disabled_badge);
                holder.badge.setBackgroundResource(R.drawable.bg_info_panel);
                holder.badge.setTextColor(getResources().getColor(R.color.tv_text_muted));
            } else if (entry.category == CleanupManager.CATEGORY_PROTECTED) {
                holder.badge.setText(R.string.cleanup_protected_badge);
                holder.badge.setBackgroundResource(R.drawable.bg_badge_accent);
                holder.badge.setTextColor(getResources().getColor(R.color.tv_text_primary));
            } else if (entry.category == CleanupManager.CATEGORY_SYSTEM_OPTIONAL) {
                holder.badge.setText(R.string.cleanup_sys_badge);
                holder.badge.setBackgroundResource(R.drawable.bg_info_panel);
                holder.badge.setTextColor(getResources().getColor(R.color.tv_status_warn));
            } else {
                holder.badge.setText(R.string.cleanup_user_badge);
                holder.badge.setBackgroundResource(R.drawable.bg_info_panel);
                holder.badge.setTextColor(getResources().getColor(R.color.tv_text_secondary));
            }
            return convertView;
        }
    }

    private static final class ViewHolder {
        TextView label;
        TextView pkg;
        TextView badge;
    }
}
