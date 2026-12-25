package com.example;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/**
 * Minimal pure-Java read-only ContentProvider for opening USB/storage files safely
 * on Android 7.0+ (avoids FileUriExposedException without bundling AndroidX FileProvider).
 */
public class DragonFileProvider extends ContentProvider {

    public static final String AUTHORITY_SUFFIX = ".files";
    private static final String[] COLUMNS = new String[] {
            OpenableColumns.DISPLAY_NAME,
            OpenableColumns.SIZE
    };

    public static Uri buildContentUri(String packageName, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(packageName + AUTHORITY_SUFFIX)
                .appendQueryParameter("path", file.getAbsolutePath())
                .build();
    }

    private File resolveSafeFile(Uri uri) {
        if (uri == null) {
            return null;
        }
        String rawPath = uri.getQueryParameter("path");
        if (rawPath == null || rawPath.length() == 0) {
            return null;
        }
        try {
            File file = new File(rawPath).getCanonicalFile();
            String canonical = file.getAbsolutePath();
            if (!canonical.startsWith("/storage/")
                    && !canonical.startsWith("/mnt/")
                    && !canonical.startsWith("/sdcard")) {
                return null;
            }
            if (!file.exists() || !file.isFile() || !file.canRead()) {
                return null;
            }
            return file;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(
            Uri uri,
            String[] projection,
            String selection,
            String[] selectionArgs,
            String sortOrder) {
        File file = resolveSafeFile(uri);
        if (file == null) {
            return null;
        }
        String[] cols = projection != null ? projection : COLUMNS;
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = file.getName();
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = Long.valueOf(file.length());
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        File file = resolveSafeFile(uri);
        if (file == null) {
            return "*/*";
        }
        return guessMimeType(file.getName());
    }

    public static String guessMimeType(String fileName) {
        if (fileName == null) {
            return "*/*";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot < fileName.length() - 1) {
            String ext = fileName.substring(dot + 1).toLowerCase(Locale.US);
            if ("apk".equals(ext)) {
                return "application/vnd.android.package-archive";
            }
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime != null && mime.length() > 0) {
                return mime;
            }
        }
        return "*/*";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !mode.contains("r")) {
            throw new SecurityException("Read-only provider");
        }
        File file = resolveSafeFile(uri);
        if (file == null) {
            throw new FileNotFoundException("File not accessible: " + uri);
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }
}
