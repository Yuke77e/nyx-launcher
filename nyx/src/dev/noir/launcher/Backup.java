package dev.noir.launcher;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Files in Download/Noir (settings backup, CSV exports) and the settings as JSON. */
final class Backup {
    /** what belongs to the moment, not to the settings */
    static final String[] VOLATILE = { "trip", "tripAt", "weatherCache", "weatherCacheAt", "accOffAt", "glass", "backupUri", "liviToken", "dashTries" };
    /** history, saved or not as the user chooses */
    static final String[] HISTORY = { "journal", "chrono", "fills", "starts", "totalKm", "estKm", "estL" };

    static boolean in(String[] a, String k) {
        for (String s : a) if (s.equals(k)) return true;
        return false;
    }

    static String pack(SharedPreferences p, boolean history) throws org.json.JSONException {
        JSONObject all = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            String k = e.getKey();
            if (in(VOLATILE, k) || !history && in(HISTORY, k)) continue;
            Object v = e.getValue();
            JSONArray a = new JSONArray();
            if (v instanceof String) a.put("s").put(v);
            else if (v instanceof Integer) a.put("i").put(v);
            else if (v instanceof Long) a.put("l").put(v);
            else if (v instanceof Float) a.put("f").put((double) (Float) v);
            else if (v instanceof Boolean) a.put("b").put(v);
            else continue;
            all.put(k, a);
        }
        return new JSONObject().put("app", "noir").put("version", 1).put("prefs", all).toString(1);
    }

    /** Replaces the settings (and the history when the file holds it). Throws on a file that is not ours. */
    static void unpack(SharedPreferences p, String text) throws Exception {
        JSONObject o = new JSONObject(text);
        if (!"noir".equals(o.optString("app"))) throw new Exception("ce n'est pas une sauvegarde Nyx");
        JSONObject all = o.getJSONObject("prefs");
        SharedPreferences.Editor ed = p.edit();
        for (String k : p.getAll().keySet()) if (!in(VOLATILE, k) && !in(HISTORY, k)) ed.remove(k);
        java.util.Iterator<?> it = all.keys();
        while (it.hasNext()) {
            String k = (String) it.next();
            if (in(VOLATILE, k)) continue;
            JSONArray a = all.getJSONArray(k);
            String type = a.getString(0);
            if (type.equals("s")) ed.putString(k, a.getString(1));
            else if (type.equals("i")) ed.putInt(k, a.getInt(1));
            else if (type.equals("l")) ed.putLong(k, a.getLong(1));
            else if (type.equals("f")) ed.putFloat(k, (float) a.getDouble(1));
            else if (type.equals("b")) ed.putBoolean(k, a.getBoolean(1));
        }
        ed.commit();
    }

    /** Writes Download/Noir/name and says where it went. */
    static Uri write(Context c, String name, String mime, String text) throws Exception {
        byte[] data = text.getBytes("UTF-8");
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put("_display_name", name);
            v.put("mime_type", mime);
            v.put("relative_path", "Download/Noir");
            Uri u = c.getContentResolver().insert(Uri.parse("content://media/external/downloads"), v);
            try (OutputStream out = c.getContentResolver().openOutputStream(u)) { out.write(data); }
            return u;
        }
        File dir = new File(c.getExternalFilesDir(null), "Noir");
        dir.mkdirs();
        File f = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(data); }
        return Uri.fromFile(f);
    }

    static String read(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[4096];
        int n;
        while ((n = in.read(b)) > 0) {
            out.write(b, 0, n);
            if (out.size() > 4_000_000) throw new Exception("fichier trop gros");
        }
        return out.toString("UTF-8");
    }
}
