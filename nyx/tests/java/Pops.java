package dev.noir.launcher;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import java.io.*;
/** the volume bar, the doors and the warnings of each theme, over something that looks like CarPlay */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Pops {
    static void behind(Canvas c, boolean light) {
        Paint p = new Paint(1); c.drawColor(light ? 0xFFE8EAE4 : 0xFF23272B); java.util.Random r = new java.util.Random(5);
        for (int i = 0; i < 60; i++) { p.setColor(light ? 0xFFDDE0D6 - r.nextInt(12) : 0xFF2C3136 + r.nextInt(8)); c.save(); c.rotate(r.nextInt(8) - 14, 640, 360); c.drawRect(r.nextInt(1500) - 100, r.nextInt(900) - 100, r.nextInt(1500) - 100, r.nextInt(900) - 100, p); c.restore(); }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(16); p.setColor(light ? 0xFFFFFFFF : 0xFF454B52);
        for (int i = 0; i < 9; i++) { c.drawLine(-50, i * 110 - 40, 1330, i * 110 - 240, p); c.drawLine(i * 170 - 60, -20, i * 170 + 120, 740, p); }
        p.setStrokeWidth(22); p.setColor(0xFF3C82F6); Path q = new Path(); q.moveTo(560, 740); q.lineTo(470, 330); q.lineTo(1330, 206); c.drawPath(q, p);
    }
    static void lay(View v, Canvas c, int x, int y, int w, int h) { v.measure(View.MeasureSpec.makeMeasureSpec(w > 0 ? w : 1280, w > 0 ? 1 << 30 : 1 << 31), View.MeasureSpec.makeMeasureSpec(h > 0 ? h : 720, h > 0 ? 1 << 30 : 1 << 31)); v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight()); c.save(); c.translate(x < 0 ? (1280 - v.getMeasuredWidth()) / 2f : x, y); v.draw(c); c.restore(); }
    static void set(OverDoors.Board b, float... at) { System.arraycopy(at, 0, b.at, 0, 6); }
    void one(String id, boolean light, String tone) throws Exception {
        Context c = RuntimeEnvironment.getApplication(); SharedPreferences p = c.getSharedPreferences("noir", 0); Theme t = null; for (Theme x : Theme.ALL) if (x.id.equals(id)) t = x;
        p.edit().putString("skin", id).putString(t.key("tone"), tone).commit(); Ui.init(c); Ui.load(c, p, light); OverVolume.prefs = p;
        Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(b); behind(k, light);
        OverVolume.Bar v = new OverVolume.Bar(c, 0, 18); lay(v, k, -1, 0, v.w, v.h);
        boolean[] o = { true, false, false, true, true, false }; OverDoors.Board d = new OverDoors.Board(c, o); for (int i = 0; i < 6; i++) d.at[i] = o[i] ? 1 : 0; lay(d, k, 0, 105, d.w, d.h);
        boolean[] o2 = { false, true, false, false, false, true }; OverDoors.Board e = new OverDoors.Board(c, o2); set(e, 0, 0.45f, 0, 0, 0, 1); lay(e, k, 455, 105, e.w, e.h);
        View n = Over.notice(c, "Moteur très chaud", "Liquide à 108 °C", true); lay(n, k, 835, 130, 0, 0);
        View n2 = Over.notice(c, "Risque de verglas", "2 °C dehors", false); lay(n2, k, 860, 270, 0, 0);
        OverVolume.Bar z = new OverVolume.Bar(c, 0, 0); k.save(); k.translate(0, 0); k.scale(0.62f, 0.62f, 1280, 700); lay(z, k, 560, 500, z.w, z.h); OverVolume.Bar f = new OverVolume.Bar(c, 0, 32); lay(f, k, 560, 610, f.w, f.h); k.restore();
        try (FileOutputStream s = new FileOutputStream("target/shots/p-" + id + (light ? "L" : "") + (tone.isEmpty() || tone.equals(Tone.OWN) ? "" : "-" + tone) + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 90, s); }
    }
    void both(String id) throws Exception { one(id, false, Tone.OWN); one(id, true, Tone.OWN); }
    @Test public void nyx() throws Exception { both("nyx"); }
    @Test public void aurore() throws Exception { both("aurore"); }
    @Test public void verre() throws Exception { both("verre"); }
    @Test public void trame() throws Exception { both("trame"); }
    @Test public void galet() throws Exception { both("galet"); }
    @Test public void carbone() throws Exception { both("carbone"); }
    @Test public void metal() throws Exception { both("metal"); }
    @Test public void mercure() throws Exception { both("mercure"); }
    @Test public void sillage() throws Exception { both("sillage"); }
    @Test public void lagon() throws Exception { both("lagon"); }
    @Test public void heritage() throws Exception { both("heritage"); }
    @Test public void atelier() throws Exception { both("atelier"); }
    @Test public void digital() throws Exception { both("digital"); }
    @Test public void autoroute() throws Exception { both("autoroute"); }
    @Test public void tokyo() throws Exception { both("tokyo"); }
    @Test public void rallye() throws Exception { both("rallye"); }
    @Test public void projection() throws Exception { both("projection"); }
    @Test public void endurance() throws Exception { both("endurance"); }
    @Test public void stand() throws Exception { both("stand"); }
    @Test public void dtm() throws Exception { both("dtm"); }
    @Test public void arcade() throws Exception { both("arcade"); }
    @Test public void turbo() throws Exception { both("turbo"); }
    @Test public void fluo() throws Exception { both("fluo"); }
    @Test public void banc() throws Exception { both("banc"); }
    @Test public void electrique() throws Exception { both("electrique"); }
    @Test public void hifi() throws Exception { both("hifi"); }
    @Test public void studio() throws Exception { both("studio"); }
    @Test public void montre() throws Exception { both("montre"); }
    @Test public void cockpit() throws Exception { both("cockpit"); }
    @Test public void showroom() throws Exception { both("showroom"); }
    @Test public void hexagone() throws Exception { both("hexagone"); }
    @Test public void orbite() throws Exception { both("orbite"); }
    @Test public void console() throws Exception { both("console"); }
    @Test public void apex() throws Exception { both("apex"); }
    @Test public void sellerie() throws Exception { both("sellerie"); }
    @Test public void cocon() throws Exception { both("cocon"); }
    @Test public void ciel() throws Exception { both("ciel"); }
    @Test public void zinc() throws Exception { both("zinc"); }
    @Test public void papier() throws Exception { both("papier"); }

    static void prop(String k, String v) { org.robolectric.shadows.ShadowSystemProperties.override(k, v); }
    static java.util.List<View> windows() throws Exception { Class<?> g = Class.forName("android.view.WindowManagerGlobal"); java.lang.reflect.Field f = g.getDeclaredField("mViews"); f.setAccessible(true); return new java.util.ArrayList<>((java.util.List<View>) f.get(g.getMethod("getInstance").invoke(null))); }
    static <T> T window(Class<T> c) throws Exception { for (View v : windows()) if (c.isInstance(v)) return c.cast(v); return null; }
    static void ok(boolean b, String what) { if (!b) throw new AssertionError(what); }
    static void frames(View v, int n) { Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888); for (int i = 0; i < n; i++) { ThemeShots.idle(16); v.draw(new Canvas(b)); } }
    static void said(MainActivity a, int v) { a.sendBroadcast(new Intent("com.qf.action.VOLUME_CHANGED").putExtra("EXTRA_VOLUME_VALUE", v)); ThemeShots.idle(5); }
    static void doors(MainActivity a, int bits) { a.sendBroadcast(new Intent("com.qf.vehicle.action.DATA_SHARE").putExtra("extra_DATA_SHARE", new byte[] { 46, 3, (byte) bits })); ThemeShots.idle(5); }
    /** what the unit says, and what then opens and closes */
    @Test public void flow() throws Exception {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); prop("debug.nyx.volume", "0"); prop("sys.media.vol", "12");
        MainActivity a = Fix53.open("carbone", false, 1);
        said(a, 12); said(a, 13); prop("sys.media.vol", "13"); said(a, 13); ok(window(OverVolume.Bar.class) == null, "the unit's own bar is still there");
        prop("debug.nyx.volume", "1"); prop("sys.media.vol", "14"); said(a, 14); OverVolume.Bar b = window(OverVolume.Bar.class); ok(b != null, "bar"); ok(b.to == 14, "level " + b.to);
        prop("sys.media.vol", "17"); OverVolume.look(); ThemeShots.idle(5); ok(b.to == 17 && window(OverVolume.Bar.class) == b, "same bar, seen without a message"); 
        ThemeShots.idle(2500); ok(OverVolume.visible(), "too soon"); ThemeShots.idle(1500); ok(!OverVolume.visible() && window(OverVolume.Bar.class) == null, "closed");
        a.sendBroadcast(new Intent("com.qf.action.MUTE_EQ").putExtra("extra_mute_status", true)); ThemeShots.idle(5); b = window(OverVolume.Bar.class); ok(b != null && b.to == 0, "mute"); a.sendBroadcast(new Intent("com.qf.action.MUTE_EQ").putExtra("extra_mute_status", false)); ThemeShots.idle(5); ok(b.to == 17, "back to " + b.to); ThemeShots.idle(4000);
        // a call: another level, then the knob turned during it
        said(a, 8); ok(!OverVolume.visible(), "only the source changed"); said(a, 9); ok(OverVolume.visible(), "call volume"); ThemeShots.idle(4000);
        said(a, 17); ok(!OverVolume.visible(), "music again");
        prop("sys.qf.backcar_state", "true"); prop("sys.media.vol", "18"); said(a, 18); ok(!OverVolume.visible(), "reversing"); prop("sys.qf.backcar_state", "false");
        // doors: Nyx in front with its own car, then another app
        doors(a, 0x80); ok(OverDoors.elsewhere && window(OverDoors.Board.class) == null, "3D car is there"); doors(a, 0); 
        android.provider.Settings.Global.getInt(a.getContentResolver(), a.getPackageName() + "KeyIfHideDoorView");
        a.onPause(); a.onStop(); ok(android.provider.Settings.Global.getInt(a.getContentResolver(), a.getPackageName() + "KeyIfHideDoorView") == 1, "unit's window kept quiet");
        doors(a, 0x80); OverDoors.Board d = window(OverDoors.Board.class); ok(d != null, "door window"); doors(a, 0x88); ok(window(OverDoors.Board.class) == d, "same one"); ThemeShots.idle(300); 
        doors(a, 0); ThemeShots.idle(1500); ok(!OverDoors.visible() && window(OverDoors.Board.class) == null, "all shut");
        doors(a, 0x40); ThemeShots.idle(9000); ok(OverDoors.visible(), "10 s"); ThemeShots.idle(2000); ok(!OverDoors.visible(), "after 10 s"); doors(a, 0);
        a.prefs.edit().putInt("doorsLook", 1).commit(); a.updateDoorPopup(); ok(android.provider.Settings.Global.getInt(a.getContentResolver(), a.getPackageName() + "KeyIfHideDoorView") == 0, "the unit's again"); doors(a, 0x40); ok(!OverDoors.visible(), "not both"); doors(a, 0);
        a.prefs.edit().putInt("doorsLook", 0).commit(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false); a.updateDoorPopup(); ok(android.provider.Settings.Global.getInt(a.getContentResolver(), a.getPackageName() + "KeyIfHideDoorView") == 0, "no permission: the unit's");
        a.extras.alert("Risque de verglas", "2 °C dehors", false); ThemeShots.idle(100); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); a.extras.alert("Risque de verglas", "2 °C dehors", false); ThemeShots.idle(100); Over.hide();
        a.finish();
    }
    /** its place in the settings, a warning and a few words inside Nyx */
    @Test public void page() throws Exception {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); String[] ids = { "nyx", "carbone", "papier", "galet" };
        for (int i = 0; i < ids.length; i++) {
            prop("debug.nyx.volume", i == 0 ? "0" : "1"); MainActivity a = Fix53.open(ids[i], i % 2 == 1, 1);
            if (i < 2) { a.extras.alert("Risque de verglas", "2 °C dehors", false); a.toast("Noté dans le carnet de pleins"); } else { a.extras.critical("Moteur très chaud", "Liquide de refroidissement à 108 °C"); a.toast("OBD non connecté"); }
            ThemeShots.idle(400); ThemeShots.frames(a, 3); ThemeShots.shot(a, "q-" + ids[i]);
            a.showSettings(true); a.openPage("Apparence"); ThemeShots.idle(400); if (i == 0) Film.word(a.settingsBody, "Installer").performClick();
            View w = Film.word(a.settingsBody, i == 0 ? "Installer" : "Du thème"); ThemeShots.frames(a, 2); int[] at = new int[2]; Film.word(a.settingsBody, "Portes").getLocationOnScreen(at); ((android.widget.ScrollView) a.settingsBody.getParent()).scrollBy(0, at[1] - 560); ThemeShots.frames(a, 3); ThemeShots.shot(a, "q-" + ids[i] + "-page");
            Film.word(a.settingsBody, "Volume").performClick(); if (i > 0) ok(OverVolume.visible(), "sample"); ThemeShots.idle(6000); ok(!OverVolume.visible(), "sample over");
            Film.word(a.settingsBody, "Portes").performClick(); ok(OverDoors.visible(), "door sample"); ThemeShots.idle(6000); ok(!OverDoors.visible(), "door sample over"); a.finish();
        }
    }

    /** three seconds of each: the knob, a door, the tailgate */
    void film(String id, boolean light) throws Exception {
        Context c = RuntimeEnvironment.getApplication(); SharedPreferences p = c.getSharedPreferences("noir", 0); p.edit().putString("skin", id).commit(); Ui.init(c); Ui.load(c, p, light); OverVolume.prefs = p;
        Bitmap back = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); behind(new Canvas(back), light); File dir = new File("target/shots/" + id); dir.mkdirs();
        OverVolume.Bar v = new OverVolume.Bar(c, 0, 12); OverDoors.Board d = new OverDoors.Board(c, new boolean[6]); v.layout(0, 0, v.w, v.h); d.layout(0, 0, d.w, d.h);
        for (int f = 0; f < 105; f++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(33));
            if (f >= 10 && f <= 34 && f % 2 == 0) v.set(12 + (f - 8) / 2); if (f >= 60 && f <= 80 && f % 2 == 0) v.set(25 - (f - 58));
            if (f == 14) d.set(new boolean[] { true, false, false, false, false, false }); if (f == 40) d.set(new boolean[] { true, false, false, true, true, false }); if (f == 80) d.set(new boolean[6]);
            Bitmap b = back.copy(Bitmap.Config.ARGB_8888, true); Canvas k = new Canvas(b); k.save(); k.translate((1280 - v.w) / 2f, 0); v.draw(k); k.restore(); k.save(); k.translate((1280 - d.w) / 2f, 60 + (720 - 60 - d.h) / 2f + 12); d.draw(k); k.restore();
            try (FileOutputStream s = new FileOutputStream(new File(dir, String.format("%03d.jpg", f)))) { b.compress(Bitmap.CompressFormat.JPEG, 94, s); }
        }
    }
    @Test public void f0() throws Exception { film("nyx", false); }
    @Test public void f1() throws Exception { film("aurore", false); }
    @Test public void f2() throws Exception { film("verre", false); }
    @Test public void f3() throws Exception { film("trame", false); }
    @Test public void f4() throws Exception { film("galet", true); }
    @Test public void f5() throws Exception { film("carbone", false); }
    @Test public void f6() throws Exception { film("metal", false); }
    @Test public void f7() throws Exception { film("papier", true); }
    @Test public void tints() throws Exception { one("papier", false, Tone.BW); one("papier", true, Tone.BW); one("aurore", false, "free:150:0.6:0"); one("metal", true, Tone.BW); Context c = RuntimeEnvironment.getApplication(); c.getSharedPreferences("noir", 0).edit().putInt("volumeLook", 1).commit(); }
}
