package id.jiplak.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/** ContentProvider minimal untuk membagikan file foto tangkapan ke aplikasi kamera. */
public class MyFileProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    private File fileFor(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null) return null;
        File f = new File(getContext().getFilesDir(), name);
        if (f.exists()) return f;
        f = new File(getContext().getExternalFilesDir(null), name);
        return f;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null) throw new FileNotFoundException(uri.toString());
        boolean write = mode != null && mode.contains("w");
        // Saat menulis, file hasil jepretan BELUM ada: aplikasi kamera yang
        // membuatnya lewat provider ini. Jadi jangan tolak file yang belum
        // ada pada mode tulis — buat file + folder induknya dulu.
        File f = new File(getContext().getFilesDir(), name);
        if (!write && !f.exists()) {
            File ext = getContext().getExternalFilesDir(null);
            if (ext != null) f = new File(ext, name);
        }
        if (write) {
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            int m = ParcelFileDescriptor.MODE_CREATE
                    | ParcelFileDescriptor.MODE_TRUNCATE
                    | ParcelFileDescriptor.MODE_READ_WRITE;
            return ParcelFileDescriptor.open(f, m);
        }
        if (!f.exists()) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "image/jpeg"; }

    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        File f = fileFor(uri);
        MatrixCursor c = new MatrixCursor(new String[]{"_display_name", "_size"});
        if (f != null && f.exists()) c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }

    public static Uri uriFor(android.content.Context ctx, File file) {
        return new Uri.Builder().scheme("content")
                .authority("id.jiplak.app.provider")
                .appendPath(file.getName()).build();
    }
}
