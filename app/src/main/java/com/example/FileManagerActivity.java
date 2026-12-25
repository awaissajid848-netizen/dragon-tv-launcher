package com.example;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Built-in ultra-lightweight USB & local storage file browser for TV remotes.
 * Detects attached USB drives automatically, navigates with D-pad/OK/BACK,
 * and opens videos, audio, images, documents, and APKs safely.
 */
public class FileManagerActivity extends Activity {

    private static final int REQ_STORAGE_PERMISSION = 401;

    private static final String[] KNOWN_USB_ROOTS = new String[] {
            "/mnt/usb",
            "/mnt/usb_storage",
            "/mnt/usbhost",
            "/mnt/usbhost1",
            "/mnt/usbhost2",
            "/mnt/sda",
            "/mnt/sda1",
            "/mnt/sdb1",
            "/mnt/udisk",
            "/storage/usb",
            "/storage/usbdisk",
            "/storage/udisk"
    };

    private static final String[] EXTERNAL_FILE_MANAGERS = new String[] {
            "com.estrongs.android.pop",
            "com.mixplorer",
            "pl.solidexplorer2",
            "com.alphainventor.filemanager",
            "com.cxinventor.file.explorer",
            "com.lonelycatgames.Xplore",
            "com.android.documentsui",
            "com.google.android.documentsui"
    };

    private Button btnBack;
    private Button btnRefresh;
    private Button btnExternalFm;
    private TextView tvPath;
    private ListView listFiles;
    private TextView tvEmpty;

    private FileListAdapter adapter;
    private File currentDir;

    private static final class FileEntry {
        final String title;
        final String subtitle;
        final String badge;
        final File file;
        final boolean isParentNav;
        final boolean isDirectory;

        FileEntry(String title, String subtitle, String badge, File file, boolean isParentNav, boolean isDirectory) {
            this.title = title;
            this.subtitle = subtitle;
            this.badge = badge;
            this.file = file;
            this.isParentNav = isParentNav;
            this.isDirectory = isDirectory;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_file_manager);

        btnBack = (Button) findViewById(R.id.btn_fm_back);
        btnRefresh = (Button) findViewById(R.id.btn_fm_refresh);
        btnExternalFm = (Button) findViewById(R.id.btn_fm_external);
        tvPath = (TextView) findViewById(R.id.tv_fm_path);
        listFiles = (ListView) findViewById(R.id.list_fm_files);
        tvEmpty = (TextView) findViewById(R.id.tv_fm_empty);

        adapter = new FileListAdapter(LayoutInflater.from(this));
        listFiles.setAdapter(adapter);

        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                navigateUpOrFinish();
            }
        });

        btnRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                reloadCurrentView();
            }
        });

        btnExternalFm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openExternalFileManager();
            }
        });

        listFiles.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                FileEntry entry = adapter.getItem(position);
                if (entry == null) {
                    return;
                }
                if (entry.isParentNav) {
                    navigateUpOrFinish();
                } else if (entry.isDirectory) {
                    openDirectory(entry.file);
                } else {
                    openFileWithSystem(entry.file);
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (needsRuntimeStoragePermission()) {
            requestPermissions(
                    new String[] { Manifest.permission.READ_EXTERNAL_STORAGE },
                    REQ_STORAGE_PERMISSION);
        } else {
            reloadCurrentView();
        }
    }

    private boolean needsRuntimeStoragePermission() {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 32) {
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED;
        }
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_STORAGE_PERMISSION) {
            reloadCurrentView();
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void reloadCurrentView() {
        if (currentDir == null) {
            showStorageRoots();
        } else {
            openDirectory(currentDir);
        }
    }

    private void showStorageRoots() {
        currentDir = null;
        tvPath.setText(R.string.fm_roots_header);

        List<File> roots = discoverStorageRoots();
        List<FileEntry> entries = new ArrayList<FileEntry>();
        for (int i = 0; i < roots.size(); i++) {
            File root = roots.get(i);
            String path = root.getAbsolutePath();
            String label = isLikelyUsbPath(path)
                    ? "USB Drive — " + root.getName()
                    : "Internal / SD Storage";
            String badge = isLikelyUsbPath(path) ? "USB" : "DISK";
            entries.add(new FileEntry(label, path, badge, root, false, true));
        }

        showEntries(entries, getString(R.string.fm_no_storage));
    }

    private List<File> discoverStorageRoots() {
        Set<String> seenPaths = new LinkedHashSet<String>();
        List<File> roots = new ArrayList<File>();

        File primary = Environment.getExternalStorageDirectory();
        addIfReadableDir(primary, seenPaths, roots);

        for (int i = 0; i < KNOWN_USB_ROOTS.length; i++) {
            File f = new File(KNOWN_USB_ROOTS[i]);
            addIfReadableDir(f, seenPaths, roots);
        }

        // Check /storage/* children (catches UUID-named USB flash drives on Android 6+)
        File storageDir = new File("/storage");
        if (storageDir.exists() && storageDir.isDirectory() && storageDir.canRead()) {
            File[] children = storageDir.listFiles();
            if (children != null) {
                for (int i = 0; i < children.length; i++) {
                    File child = children[i];
                    if (child == null) {
                        continue;
                    }
                    String name = child.getName();
                    if ("self".equalsIgnoreCase(name)) {
                        continue;
                    }
                    addIfReadableDir(child, seenPaths, roots);
                }
            }
        }

        // Read /proc/mounts (read-only) to find mounted FAT/exFAT/NTFS USB drives on Android 4.0 TVs
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader("/proc/mounts"), 512);
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\\s+");
                if (parts.length < 3) {
                    continue;
                }
                String mountPoint = parts[1];
                String fsType = parts[2].toLowerCase(Locale.US);
                if (mountPoint.startsWith("/mnt/") || mountPoint.startsWith("/storage/")) {
                    if (fsType.contains("vfat") || fsType.contains("exfat")
                            || fsType.contains("ntfs") || fsType.contains("fuse")
                            || fsType.contains("sdcardfs")) {
                        addIfReadableDir(new File(mountPoint), seenPaths, roots);
                    }
                }
            }
        } catch (IOException ignored) {
            // Skip unreadable mount table.
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    // Nothing to do.
                }
            }
        }

        return roots;
    }

    private void addIfReadableDir(File dir, Set<String> seen, List<File> out) {
        if (dir == null || !dir.exists() || !dir.isDirectory() || !dir.canRead()) {
            return;
        }
        String path;
        try {
            path = dir.getCanonicalPath();
        } catch (IOException e) {
            path = dir.getAbsolutePath();
        }
        if (seen.contains(path)) {
            return;
        }
        seen.add(path);
        out.add(new File(path));
    }

    private static boolean isLikelyUsbPath(String path) {
        if (path == null) {
            return false;
        }
        String lower = path.toLowerCase(Locale.US);
        return lower.contains("usb")
                || lower.contains("sda")
                || lower.contains("sdb")
                || lower.contains("udisk")
                || (lower.startsWith("/storage/")
                        && !lower.contains("emulated")
                        && !lower.contains("self"));
    }

    private void openDirectory(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) {
            showStorageRoots();
            return;
        }
        currentDir = dir;
        tvPath.setText(dir.getAbsolutePath());

        List<FileEntry> entries = new ArrayList<FileEntry>();
        entries.add(new FileEntry(
                "..  (Up / Back)",
                "Return to parent folder or storage list",
                "UP",
                dir.getParentFile(),
                true,
                true));

        File[] children = dir.listFiles();
        if (children != null && children.length > 0) {
            List<File> dirs = new ArrayList<File>();
            List<File> files = new ArrayList<File>();
            for (int i = 0; i < children.length; i++) {
                File f = children[i];
                if (f == null || f.getName().startsWith(".")) {
                    continue;
                }
                if (f.isDirectory()) {
                    dirs.add(f);
                } else if (f.isFile()) {
                    files.add(f);
                }
            }
            Comparator<File> byName = new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return a.getName().compareToIgnoreCase(b.getName());
                }
            };
            Collections.sort(dirs, byName);
            Collections.sort(files, byName);

            for (int i = 0; i < dirs.size(); i++) {
                File d = dirs.get(i);
                entries.add(new FileEntry(d.getName(), "Folder", "DIR", d, false, true));
            }
            for (int i = 0; i < files.size(); i++) {
                File f = files.get(i);
                String sizeText = formatFileSize(f.length());
                String badge = classifyFileBadge(f.getName());
                entries.add(new FileEntry(f.getName(), sizeText, badge, f, false, false));
            }
        }

        showEntries(entries, getString(R.string.fm_folder_empty));
    }

    private void showEntries(List<FileEntry> entries, String emptyMessage) {
        adapter.setItems(entries);
        if (entries.isEmpty()) {
            listFiles.setVisibility(View.GONE);
            tvEmpty.setText(emptyMessage);
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            tvEmpty.setVisibility(View.GONE);
            listFiles.setVisibility(View.VISIBLE);
            listFiles.requestFocus();
        }
    }

    private void openFileWithSystem(final File file) {
        if (file == null || !file.exists()) {
            Toast.makeText(this, R.string.fm_file_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        String mime = DragonFileProvider.guessMimeType(file.getName());
        Uri uri;
        if (Build.VERSION.SDK_INT >= 24) {
            uri = DragonFileProvider.buildContentUri(getPackageName(), file);
        } else {
            uri = Uri.fromFile(file);
        }

        Intent viewIntent = new Intent(Intent.ACTION_VIEW);
        viewIntent.setDataAndType(uri, mime);
        viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            startActivity(viewIntent);
        } catch (ActivityNotFoundException e) {
            showNoViewerDialog(file, mime);
        } catch (SecurityException e) {
            Toast.makeText(this, "Permission denied opening " + file.getName(), Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            Toast.makeText(this, "Cannot open file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showNoViewerDialog(File file, String mime) {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(file.getName())
                .setMessage("No app on this TV can open this file type (" + mime + ").\n\n"
                        + "Path: " + file.getAbsolutePath())
                .setPositiveButton(R.string.action_close, null)
                .setNeutralButton(R.string.fm_open_system_app, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openExternalFileManager();
                    }
                })
                .show();
    }

    private void openExternalFileManager() {
        PackageManager pm = getPackageManager();
        for (int i = 0; i < EXTERNAL_FILE_MANAGERS.length; i++) {
            Intent intent = pm.getLaunchIntentForPackage(EXTERNAL_FILE_MANAGERS[i]);
            if (intent != null) {
                try {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    return;
                } catch (RuntimeException ignored) {
                    // Try next candidate.
                }
            }
        }
        // Fallback to Android system document picker (API 19+)
        if (Build.VERSION.SDK_INT >= 19) {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("*/*");
            if (picker.resolveActivity(pm) != null) {
                try {
                    startActivity(picker);
                    return;
                } catch (RuntimeException ignored) {
                    // Fall through.
                }
            }
        }
        Toast.makeText(this, R.string.fm_no_external_app, Toast.LENGTH_LONG).show();
    }

    private void navigateUpOrFinish() {
        if (currentDir == null) {
            finish();
            return;
        }
        List<File> roots = discoverStorageRoots();
        String currentPath = currentDir.getAbsolutePath();
        for (int i = 0; i < roots.size(); i++) {
            if (currentPath.equals(roots.get(i).getAbsolutePath())) {
                showStorageRoots();
                return;
            }
        }
        File parent = currentDir.getParentFile();
        if (parent != null && parent.canRead()) {
            openDirectory(parent);
        } else {
            showStorageRoots();
        }
    }

    public static String classifyFileBadge(String fileName) {
        if (fileName == null) {
            return "FILE";
        }
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".apk")) {
            return "APK";
        }
        if (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                || lower.endsWith(".mov") || lower.endsWith(".webm") || lower.endsWith(".ts")) {
            return "VIDEO";
        }
        if (lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".flac")
                || lower.endsWith(".m4a") || lower.endsWith(".aac")) {
            return "AUDIO";
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".webp") || lower.endsWith(".bmp")) {
            return "IMG";
        }
        if (lower.endsWith(".txt") || lower.endsWith(".pdf") || lower.endsWith(".log")) {
            return "DOC";
        }
        return "FILE";
    }

    public static String formatFileSize(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        long kb = bytes / 1024L;
        if (kb < 1024L) {
            return kb + " KB";
        }
        long mb = kb / 1024L;
        if (mb < 1024L) {
            return mb + " MB";
        }
        double gb = bytes / (1024.0 * 1024.0 * 1024.0);
        return String.format(Locale.US, "%.1f GB", gb);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            navigateUpOrFinish();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            openExternalFileManager();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private final class FileListAdapter extends BaseAdapter {
        private final LayoutInflater inflater;
        private List<FileEntry> items = Collections.emptyList();

        FileListAdapter(LayoutInflater inflater) {
            this.inflater = inflater;
        }

        void setItems(List<FileEntry> newItems) {
            this.items = newItems != null ? newItems : Collections.<FileEntry>emptyList();
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public FileEntry getItem(int position) {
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
                convertView = inflater.inflate(R.layout.item_file_entry, parent, false);
                holder = new ViewHolder();
                holder.title = (TextView) convertView.findViewById(R.id.tv_file_title);
                holder.subtitle = (TextView) convertView.findViewById(R.id.tv_file_subtitle);
                holder.badge = (TextView) convertView.findViewById(R.id.tv_file_badge);
                convertView.setTag(holder);
            } else {
                holder = (ViewHolder) convertView.getTag();
            }

            FileEntry entry = items.get(position);
            holder.title.setText(entry.title);
            holder.subtitle.setText(entry.subtitle);
            holder.badge.setText(entry.badge);

            if ("USB".equals(entry.badge) || "APK".equals(entry.badge)) {
                holder.badge.setBackgroundResource(R.drawable.bg_badge_accent);
                holder.badge.setTextColor(getResources().getColor(R.color.tv_text_primary));
            } else if ("DIR".equals(entry.badge)) {
                holder.badge.setBackgroundResource(R.drawable.bg_info_panel);
                holder.badge.setTextColor(0xFFD4A017);
            } else {
                holder.badge.setBackgroundResource(R.drawable.bg_info_panel);
                holder.badge.setTextColor(getResources().getColor(R.color.tv_text_secondary));
            }
            return convertView;
        }
    }

    private static final class ViewHolder {
        TextView title;
        TextView subtitle;
        TextView badge;
    }
}
