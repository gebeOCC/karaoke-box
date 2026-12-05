package com.karaokebox.app;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.webkit.WebResourceResponse;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The remembered songs folder.
 *
 * pick()   opens Android's folder picker and keeps a lasting read permission to the chosen folder.
 * saved()  says which folder is remembered, whether Android still allows reading it, and whether it has been listed.
 * scan()   lists every song, background, SoundFont and sound clip in it (all subfolders) into an index file.
 * forget() lets go of the folder.
 *
 * The page reads the index at /_kb_/index and each file at /_kb_/doc?id=… (see serve(), called by
 * KaraokeWebViewClient). Files are read straight from storage; ranges are supported so audio and video can seek.
 */
@CapacitorPlugin(name = "Folder")
public class FolderPlugin extends Plugin {

    private static final String PREFS = "karaokebox.folder";
    private static final String KEY_TREE = "tree";
    private static final String KEY_NAME = "name";
    private static final String KEY_INDEXED = "indexedTree";
    private static final String INDEX_FILE = "songs-index.txt";
    private static final Pattern WANTED = Pattern.compile(
        "\\.(mid|midi|kar|rmi|mp4|webm|mkv|mov|m4v|mp3|m4a|aac|ogg|oga|opus|wav|flac|cdg|sf2|jpe?g|png|webp|gif|bmp|avif)$",
        Pattern.CASE_INSENSITIVE
    );

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Uri savedTree(Context c) {
        String s = prefs(c).getString(KEY_TREE, null);
        return s == null ? null : Uri.parse(s);
    }

    private static File indexFile(Context c) {
        return new File(c.getFilesDir(), INDEX_FILE);
    }

    // ---------------------------------------------------------------- choose the folder

    @PluginMethod
    public void pick(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        Uri old = savedTree(getContext());
        if (old != null) intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, old);
        startActivityForResult(call, intent, "picked");
    }

    @ActivityCallback
    private void picked(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        if (result.getResultCode() != Activity.RESULT_OK || data == null || data.getData() == null) {
            call.reject("Folder choice cancelled", "CANCELLED");
            return;
        }
        Uri tree = data.getData();
        ContentResolver cr = getContext().getContentResolver();
        try {
            cr.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            call.reject("Android did not let the app keep this folder: " + e.getMessage());
            return;
        }
        Uri old = savedTree(getContext());
        if (old != null && !old.equals(tree)) {
            try {
                cr.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
        }
        String name = displayName(tree);
        prefs(getContext()).edit().putString(KEY_TREE, tree.toString()).putString(KEY_NAME, name).remove(KEY_INDEXED).apply();
        JSObject ret = new JSObject();
        ret.put("uri", tree.toString());
        ret.put("name", name);
        call.resolve(ret);
    }

    @PluginMethod
    public void saved(PluginCall call) {
        Context c = getContext();
        Uri tree = savedTree(c);
        JSObject ret = new JSObject();
        if (tree == null) {
            call.resolve(ret);
            return;
        }
        boolean granted = false;
        for (UriPermission p : c.getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().equals(tree) && p.isReadPermission()) granted = true;
        }
        ret.put("uri", tree.toString());
        ret.put("name", prefs(c).getString(KEY_NAME, ""));
        ret.put("granted", granted);
        ret.put("indexed", tree.toString().equals(prefs(c).getString(KEY_INDEXED, null)) && indexFile(c).exists());
        call.resolve(ret);
    }

    @PluginMethod
    public void forget(PluginCall call) {
        Context c = getContext();
        Uri tree = savedTree(c);
        if (tree != null) {
            try {
                c.getContentResolver().releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
        }
        prefs(c).edit().clear().apply();
        //noinspection ResultOfMethodCallIgnored
        indexFile(c).delete();
        call.resolve();
    }

    // ---------------------------------------------------------------- list the folder

    @PluginMethod
    public void scan(PluginCall call) {
        Context c = getContext();
        Uri tree = savedTree(c);
        if (tree == null) {
            call.reject("No songs folder chosen yet");
            return;
        }
        new Thread(() -> {
            try {
                String rootId = DocumentsContract.getTreeDocumentId(tree);
                String rootName = prefs(c).getString(KEY_NAME, "Songs");
                File tmp = new File(c.getFilesDir(), INDEX_FILE + ".tmp");
                int[] count = { 0 };
                try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 1 << 16)) {
                    walk(c.getContentResolver(), tree, rootId, rootName + "/", w, count);
                }
                File idx = indexFile(c);
                if (idx.exists() && !idx.delete()) throw new IOException("could not replace the old song list");
                if (!tmp.renameTo(idx)) throw new IOException("could not save the song list");
                prefs(c).edit().putString(KEY_INDEXED, tree.toString()).apply();
                JSObject ret = new JSObject();
                ret.put("count", count[0]);
                call.resolve(ret);
            } catch (Exception e) {
                call.reject(String.valueOf(e.getMessage()));
            }
        }).start();
    }

    /** One query per folder, asking only for the columns needed, keeps tens of thousands of files quick to list. */
    private void walk(ContentResolver cr, Uri tree, String docId, String path, Writer w, int[] count) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        List<String[]> dirs = new ArrayList<>();
        String[] cols = { Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE };
        try (Cursor cur = cr.query(children, cols, null, null, null)) {
            if (cur == null) return;
            while (cur.moveToNext()) {
                String id = cur.getString(0), name = cur.getString(1), mime = cur.getString(2);
                if (id == null || name == null || name.startsWith(".") || name.indexOf('\t') >= 0 || name.indexOf('\n') >= 0) continue;
                if (Document.MIME_TYPE_DIR.equals(mime)) {
                    dirs.add(new String[] { id, name });
                    continue;
                }
                if (!WANTED.matcher(name).find()) continue;
                long size = cur.isNull(3) ? 0 : cur.getLong(3);
                w.write(path);
                w.write(name);
                w.write('\t');
                w.write(id);
                w.write('\t');
                w.write(Long.toString(size));
                w.write('\n');
                if (++count[0] % 2000 == 0) {
                    JSObject p = new JSObject();
                    p.put("count", count[0]);
                    notifyListeners("scanProgress", p);
                }
            }
        } catch (SecurityException e) {
            return; // a subfolder Android will not let the app read: skip it
        }
        for (String[] d : dirs) walk(cr, tree, d[0], path + d[1] + "/", w, count);
    }

    private String displayName(Uri tree) {
        String rootId = DocumentsContract.getTreeDocumentId(tree);
        Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
        try (Cursor cur = getContext().getContentResolver().query(root, new String[] { Document.COLUMN_DISPLAY_NAME }, null, null, null)) {
            if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
        } catch (Exception ignored) {}
        int i = Math.max(rootId.lastIndexOf('/'), rootId.lastIndexOf(':'));
        return i >= 0 && i < rootId.length() - 1 ? rootId.substring(i + 1) : "Songs";
    }

    // ---------------------------------------------------------------- serve the index and files to the page

    /** Answers /_kb_/index and /_kb_/doc?id=… for the page. Called on the WebView's request thread. */
    static WebResourceResponse serve(Context c, Uri url, Map<String, String> requestHeaders) {
        try {
            String path = url.getPath();
            if ("/_kb_/index".equals(path)) {
                File idx = indexFile(c);
                if (!idx.exists()) return status(404, "Not Found");
                Map<String, String> h = new HashMap<>();
                h.put("Cache-Control", "no-store");
                return new WebResourceResponse("text/plain", "utf-8", 200, "OK", h, new FileInputStream(idx));
            }
            if ("/_kb_/doc".equals(path)) {
                Uri tree = savedTree(c);
                String id = url.getQueryParameter("id");
                if (tree == null || id == null) return status(404, "Not Found");
                Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                ParcelFileDescriptor pfd = c.getContentResolver().openFileDescriptor(doc, "r");
                if (pfd == null) return status(404, "Not Found");
                long total = pfd.getStatSize();
                FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(pfd);
                String mime = mimeOf(c, doc, id);
                Map<String, String> h = new HashMap<>();
                h.put("Accept-Ranges", "bytes");
                h.put("Cache-Control", "no-store");
                String range = header(requestHeaders, "Range");
                if (range != null && total > 0 && range.startsWith("bytes=")) {
                    String[] se = range.substring(6).split(",")[0].trim().split("-", -1);
                    long start, end;
                    if (se[0].isEmpty()) {
                        start = Math.max(0, total - Long.parseLong(se[1]));
                        end = total - 1;
                    } else {
                        start = Long.parseLong(se[0]);
                        end = se.length > 1 && !se[1].isEmpty() ? Math.min(Long.parseLong(se[1]), total - 1) : total - 1;
                    }
                    if (start >= total || start > end) {
                        in.close();
                        h.put("Content-Range", "bytes */" + total);
                        return new WebResourceResponse(mime, null, 416, "Range Not Satisfiable", h, new ByteArrayInputStream(new byte[0]));
                    }
                    in.getChannel().position(start);
                    long len = end - start + 1;
                    h.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
                    h.put("Content-Length", Long.toString(len));
                    return new WebResourceResponse(mime, null, 206, "Partial Content", h, new Limited(in, len));
                }
                if (total >= 0) h.put("Content-Length", Long.toString(total));
                return new WebResourceResponse(mime, null, 200, "OK", h, in);
            }
        } catch (Exception e) {
            return status(404, "Not Found");
        }
        return status(404, "Not Found");
    }

    private static WebResourceResponse status(int code, String reason) {
        return new WebResourceResponse("text/plain", "utf-8", code, reason, new HashMap<>(), new ByteArrayInputStream(new byte[0]));
    }

    private static String header(Map<String, String> headers, String name) {
        if (headers == null) return null;
        for (Map.Entry<String, String> e : headers.entrySet()) if (name.equalsIgnoreCase(e.getKey())) return e.getValue();
        return null;
    }

    private static String mimeOf(Context c, Uri doc, String id) {
        String m = null;
        try {
            m = c.getContentResolver().getType(doc);
        } catch (Exception ignored) {}
        if (m != null && !m.equals("application/octet-stream")) return m;
        String ext = id.substring(id.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        switch (ext) {
            case "mp3": return "audio/mpeg";
            case "m4a": case "aac": return "audio/mp4";
            case "ogg": case "oga": case "opus": return "audio/ogg";
            case "wav": return "audio/wav";
            case "flac": return "audio/flac";
            case "mp4": case "m4v": return "video/mp4";
            case "webm": return "video/webm";
            case "mkv": return "video/x-matroska";
            case "mov": return "video/quicktime";
            case "jpg": case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "webp": return "image/webp";
            case "gif": return "image/gif";
            default: return "application/octet-stream";
        }
    }

    /** Reads at most n bytes: the slice of the file a range request asked for. */
    private static final class Limited extends FilterInputStream {

        private long left;

        Limited(InputStream in, long n) {
            super(in);
            left = n;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) return -1;
            int b = super.read();
            if (b >= 0) left--;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int n = super.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }

        @Override
        public int available() throws IOException {
            return (int) Math.min(super.available(), left);
        }
    }
}
