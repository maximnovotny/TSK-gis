package cz.diktafon;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * Sdílení nahrávek jiným aplikacím jen pro čtení: content://cz.diktafon.share/rec/&lt;soubor&gt;.
 * Přístup dostane jen aplikace, které ho udělí sdílecí intent (FLAG_GRANT_READ_URI_PERMISSION).
 */
public class ShareProvider extends ContentProvider {

    static final String AUTHORITY = "cz.diktafon.share";

    static Uri uri(String file) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("rec").appendPath(file).build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private File file(Uri uri) throws FileNotFoundException {
        if (getContext() == null || uri.getPathSegments().size() != 2 || !"rec".equals(uri.getPathSegments().get(0))) {
            throw new FileNotFoundException(uri.toString());
        }
        File dir = Store.dir(getContext());
        File f = new File(dir, uri.getLastPathSegment());
        try {
            if (!f.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile())) throw new FileNotFoundException();
        } catch (IOException e) {
            throw new FileNotFoundException(uri.toString());
        }
        if (!f.isFile()) throw new FileNotFoundException(uri.toString());
        return f;
    }

    /** Čitelné jméno souboru podle názvu nahrávky. */
    private String displayName(File f) {
        try {
            JSONArray a = new JSONArray(Store.json(getContext()));
            for (int i = 0; i < a.length(); i++) {
                JSONObject it = a.getJSONObject(i);
                if (f.getName().equals(it.optString("file"))) {
                    String t = it.optString("title").replaceAll("[\\\\/:*?\"<>|\\n\\r]+", " ").trim();
                    if (!t.isEmpty()) return t + ".wav";
                }
            }
        } catch (JSONException ignored) {
        }
        return f.getName();
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("jen pro čtení");
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f;
        try {
            f = file(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = displayName(f);
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        c.addRow(row);
        return c;
    }

    @Override
    public String getType(Uri uri) {
        String p = uri.getLastPathSegment();
        return p != null && p.endsWith(".wav") ? "audio/wav" : "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
