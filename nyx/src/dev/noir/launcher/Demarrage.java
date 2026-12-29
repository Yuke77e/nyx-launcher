package dev.noir.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The unit's own start-up logo and animation, as in its factory menu. Nyx has no right to write them: it puts the
 * file in files/boot and leaves an order for leger.sh (root), which answers in a system property.
 */
final class Demarrage {
    static final String STATE = "debug.nyx.boot";
    static final int WIDTH = 1280, HEIGHT = 720;
    /** where the unit keeps its own choices; other values in tests */
    static String logos = "/system/media/logo_boot_1280x720", anims = "/system/config/logo";
    private static boolean asked;

    private static File folder(Context c) {
        File d = c.getExternalFilesDir(null);
        if (d == null) return null;
        File b = new File(d, "boot");
        b.mkdirs();
        return b;
    }

    /** Rows of the section "Démarrage du poste". */
    static void settings(final MainActivity m) {
        if (m.skip) return;
        // Android's own wallpaper shows for a moment at start-up, before the first picture of Nyx
        m.choiceRow("Fond d'écran Android (vu un instant au démarrage)", new String[] { "Mettre en noir" }, -1,
                new MainActivity.Choice() { @Override public void choose(int w) { black(m); } });
        String now = Backcar.get(STATE);
        if (now.isEmpty()) {
            m.choiceRow(asked ? "À taper une fois en root :\n" + Stock.COMMAND : "Logo et animation du poste",
                    new String[] { "Activer" }, asked ? 0 : -1,
                    new MainActivity.Choice() { @Override public void choose(int w) { asked = !asked; m.fillSettings(); } });
            return;
        }
        final String logo = m.prefs.getString("bootLogo", ""), anim = m.prefs.getString("bootAnim", "");
        final String[] logoWords = { "nyx", "image", "origine" };
        m.choiceRow("Logo à l'allumage", new String[] { "Nyx", "Mon image", "D'origine" }, Arrays.asList(logoWords).indexOf(logo),
                new MainActivity.Choice() { @Override public void choose(final int w) {
                    if (w == 1) { pick(m, MainActivity.REQ_BOOT_LOGO, "image/*"); return; }
                    confirm(m, "Changer le logo à l'allumage ?", new Runnable() { @Override public void run() { logo(m, logoWords[w]); } });
                } });
        final List<String> factory = factoryLogos();
        if (!factory.isEmpty()) m.choiceRow("Logos fournis avec le poste" + (logo.startsWith("usine ") ? "  ·  " + logo.substring(6) : ""),
                new String[] { "Voir les " + factory.size() }, logo.startsWith("usine ") ? 0 : -1,
                new MainActivity.Choice() { @Override public void choose(int w) { grid(m, "Logos du poste", factory, true); } });
        final String[] animWords = { "fichier", "origine" };
        m.choiceRow("Animation de démarrage", new String[] { "Mon fichier .zip", "D'origine" }, Arrays.asList(animWords).indexOf(anim),
                new MainActivity.Choice() { @Override public void choose(int w) {
                    if (w == 0) { pick(m, MainActivity.REQ_BOOT_ANIM, "*/*"); return; }
                    send(m, "anim origine", "bootAnim", "origine");
                } });
        final List<String> models = models();
        if (!models.isEmpty()) m.choiceRow("Animations fournies avec le poste" + (anim.startsWith("modele ") ? "  ·  " + (Integer.parseInt(anim.substring(7)) + 1) : ""),
                new String[] { "Voir les " + models.size() }, anim.startsWith("modele ") ? 0 : -1,
                new MainActivity.Choice() { @Override public void choose(int w) { grid(m, "Animations du poste", models, false); } });
        if (now.startsWith("echec")) m.choiceRow("Dernier essai raté : " + now.substring(now.indexOf(':') + 1), new String[] { "Actualiser" }, -1,
                new MainActivity.Choice() { @Override public void choose(int w) { m.fillSettings(); } });
    }

    static void black(final MainActivity m) {
        new Thread("fond") { @Override public void run() {
            boolean ok = true;
            try {
                Bitmap b = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.BLACK);
                android.app.WallpaperManager.getInstance(m.getApplicationContext()).setBitmap(b);
            } catch (Exception e) { ok = false; }
            final boolean done = ok;
            m.ui.post(new Runnable() { @Override public void run() { m.toast(done ? "Fond d'écran noir" : "Le poste refuse de changer le fond"); } });
        } }.start();
    }

    static List<String> factoryLogos() {
        List<String> out = new ArrayList<>();
        String[] all = new File(logos).list();
        if (all != null) for (String n : all) if (n.matches("pic_[0-9]+\\.jpg")) out.add(n.substring(0, n.length() - 4));
        java.util.Collections.sort(out);
        return out;
    }

    static List<String> models() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 6; i++) if (new File(anims, "bootanimation" + i + ".zip").isFile()) out.add(String.valueOf(i));
        return out;
    }

    private static void grid(final MainActivity m, String title, final List<String> items, final boolean isLogo) {
        final GridView g = new GridView(m);
        g.setNumColumns(isLogo ? 4 : 3);
        g.setHorizontalSpacing(Ui.u(10));
        g.setVerticalSpacing(Ui.u(10));
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                ImageView v = old != null ? (ImageView) old : new ImageView(m);
                v.setLayoutParams(new AbsListView.LayoutParams(-1, Ui.u(130)));
                v.setScaleType(ImageView.ScaleType.FIT_CENTER);
                v.setBackgroundColor(Color.BLACK);
                v.setImageBitmap(isLogo ? small(new File(logos, items.get(i) + ".jpg")) : thumb(i));
                return v;
            }
        });
        final AlertDialog d = new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(title).setView(g).setNegativeButton("Fermer", null).create();
        g.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int i, long id) {
                d.dismiss();
                final String name = items.get(i);
                if (isLogo) confirm(m, "Mettre ce logo à l'allumage ?", new Runnable() { @Override public void run() {
                    send(m, "logo usine " + name, "bootLogo", "usine " + name); } });
                else send(m, "anim modele " + items.get(i), "bootAnim", "modele " + items.get(i));
            }
        });
        m.track(d);
        d.show();
    }

    /** The i-th thumbnail of the unit's animations, by name order, as its own screen does. */
    private static Bitmap thumb(int i) {
        File[] all = new File(anims, "thumb").listFiles();
        if (all == null || i >= all.length) return null;
        Arrays.sort(all);
        return small(all[i]);
    }

    private static Bitmap small(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 4;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static void confirm(MainActivity m, String title, final Runnable yes) {
        m.track(new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle(title)
                .setMessage("À faire à l'arrêt, contact mis, sans couper le courant.")
                .setPositiveButton("Changer", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { yes.run(); } })
                .setNegativeButton("Annuler", null).show());
    }

    private static void pick(MainActivity m, int request, String type) {
        for (String action : new String[] { "android.intent.action.OPEN_DOCUMENT", Intent.ACTION_GET_CONTENT }) {
            try {
                m.startActivityForResult(new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(type), request);
                return;
            } catch (Exception ignored) {}
        }
        m.toast("Ce poste n'a pas de sélecteur de fichiers");
    }

    static void logo(final MainActivity m, final String word) {
        if (word.equals("origine")) { send(m, "logo origine", "bootLogo", word); return; }
        prepare(m, "logo.bmp", new Writer() {
            @Override public void write(OutputStream out) throws Exception {
                try (InputStream in = m.getAssets().open("boot/logo-" + word + ".png")) { bmp(BitmapFactory.decodeStream(in), out); }
            }
        }, "logo fichier", "bootLogo", word);
    }

    /** The answer of the document picker. */
    static void picked(final MainActivity m, int request, final Uri u) {
        if (request == MainActivity.REQ_BOOT_LOGO) {
            confirm(m, "Mettre cette image à l'allumage ?", new Runnable() { @Override public void run() {
                prepare(m, "logo.bmp", new Writer() {
                    @Override public void write(OutputStream out) throws Exception {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inJustDecodeBounds = true;
                        try (InputStream in = m.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
                        o.inJustDecodeBounds = false;
                        o.inSampleSize = Math.max(1, Math.min(o.outWidth / WIDTH, o.outHeight / HEIGHT));
                        try (InputStream in = m.getContentResolver().openInputStream(u)) { bmp(BitmapFactory.decodeStream(in, null, o), out); }
                    }
                }, "logo fichier", "bootLogo", "image");
            } });
        } else {
            prepare(m, "anim.zip", new Writer() {
                @Override public void write(OutputStream out) throws Exception {
                    try (InputStream in = m.getContentResolver().openInputStream(u)) { copy(in, out); }
                }
            }, "anim fichier", "bootAnim", "fichier");
        }
    }

    interface Writer { void write(OutputStream out) throws Exception; }

    private static void prepare(final MainActivity m, final String name, final Writer w, final String order, final String pref, final String value) {
        new Thread("boot") { @Override public void run() {
            boolean ok = false;
            File d = folder(m);
            if (d != null) {
                File part = new File(d, name + ".part");
                try (OutputStream out = new BufferedOutputStream(new FileOutputStream(part), 1 << 16)) {
                    w.write(out);
                    ok = true;
                } catch (Throwable e) { ok = false; }
                ok = ok && part.renameTo(new File(d, name));
            }
            final boolean done = ok;
            m.ui.post(new Runnable() { @Override public void run() {
                if (done) send(m, order, pref, value); else m.toast("Fichier illisible");
            } });
        } }.start();
    }

    private static void copy(InputStream in, OutputStream out) throws java.io.IOException {
        byte[] b = new byte[1 << 16];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }

    /** The picture whole, on black, as the 1280 x 720, 24 bit BMP the unit wants. */
    static void bmp(Bitmap src, OutputStream out) throws java.io.IOException {
        Bitmap full = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(full);
        c.drawColor(Color.BLACK);
        float k = Math.min(WIDTH / (float) src.getWidth(), HEIGHT / (float) src.getHeight());
        float w = src.getWidth() * k, h = src.getHeight() * k;
        c.drawBitmap(src, null, new RectF((WIDTH - w) / 2, (HEIGHT - h) / 2, (WIDTH + w) / 2, (HEIGHT + h) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
        ByteBuffer head = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN);
        head.put((byte) 'B').put((byte) 'M').putInt(54 + WIDTH * HEIGHT * 3).putInt(0).putInt(54);
        head.putInt(40).putInt(WIDTH).putInt(HEIGHT).putShort((short) 1).putShort((short) 24);
        head.putInt(0).putInt(WIDTH * HEIGHT * 3).putInt(2835).putInt(2835).putInt(0).putInt(0);
        out.write(head.array());
        int[] px = new int[WIDTH];
        byte[] row = new byte[WIDTH * 3];
        for (int y = HEIGHT - 1; y >= 0; y--) {
            full.getPixels(px, 0, WIDTH, 0, y, WIDTH, 1);
            for (int x = 0; x < WIDTH; x++) {
                row[x * 3] = (byte) px[x];
                row[x * 3 + 1] = (byte) (px[x] >> 8);
                row[x * 3 + 2] = (byte) (px[x] >> 16);
            }
            out.write(row);
        }
    }

    private static void send(final MainActivity m, String order, final String pref, final String value) {
        if (!Stock.order(m, order)) { m.toast("Ordre impossible à écrire"); return; }
        final String before = Backcar.get(STATE);
        m.toast("Écriture en cours…");
        m.ui.postDelayed(new Runnable() {
            int left = 30;
            @Override public void run() {
                String now = Backcar.get(STATE);
                if (now.equals(before) || now.startsWith("cours")) {
                    if (--left > 0) m.ui.postDelayed(this, 1000);
                    else m.toast("Pas de réponse du script root");
                    return;
                }
                boolean ok = now.startsWith("ok");
                if (ok) m.prefs.edit().putString(pref, value).apply();
                m.toast(ok ? "C'est fait. À vérifier au prochain démarrage du poste." : "Raté : " + now.substring(now.indexOf(':') + 1));
                if (m.settingsBody != null && m.settingsBody.isShown()) m.fillSettings();
            }
        }, 1000);
    }
}
