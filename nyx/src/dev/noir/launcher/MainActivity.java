package dev.noir.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.location.LocationManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    static final String LIVI = "dev.fio.livi";
    static final long WEATHER_EVERY = 20 * 60 * 1000L;

    final Handler ui = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;

    // Apps
    final List<App> apps = new ArrayList<>();
    /** Last loaded app list, kept across recreate() so the dock and drawer show at once. */
    static List<App> appCache;
    LinearLayout dockList;
    FrameLayout drawer;
    AppAdapter drawerAdapter;
    final List<App> shown = new ArrayList<>();
    FrameLayout settings;
    LinearLayout settingsBody;
    private TextView settingsTitle;
    private View settingsBack;

    // Media
    MediaSessionManager msm;
    MediaController controller;
    ImageView art;
    Ui.Glyph artPlaceholder, playBtn;
    TextView mediaSource, mediaTitle, mediaArtist, mediaAlbum, mediaElapsed, mediaDuration, mediaAction;
    View mediaControls, mediaProgressRow;
    Ui.Progress mediaProgress;

    // Weather
    TextView wTemp, wDesc, wRange, wCity, wSun;
    long weatherAt;
    boolean askedLocation;

    static final class App {
        ComponentName cn;
        String label;
        Drawable icon;
        String key() { return cn.flattenToShortString(); }
    }

    // ------------------------------------------------------------------ lifecycle

    final Extras extras = new Extras(this);
    final Diag diag = new Diag(this);
    final Fills fills = new Fills(this);
    final Night night = new Night(this);
    final Homes homes = new Homes(this);
    final Startup startup = new Startup(this);
    final NavScreen navScreen = new NavScreen(this);
    static final String VERSION = "3.93";
    final DashScreen dashScreen = new DashScreen(this);
    final Learn learn = new Learn(this);
    final CanLive canLive = new CanLive(this);
    final NowScreen nowScreen = new NowScreen(this);
    final LiviUi livi = new LiviUi(this);
    final Runnable liviSync = new Runnable() {
        @Override public void run() { livi.tick(); ui.postDelayed(this, 1000); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        prefs = getSharedPreferences("noir", MODE_PRIVATE);
        DashMarks.keep(prefs);
        StartVolume.prefs = prefs;
        headlightOn = readHeadlight();
        Ui.load(this, prefs, wantLight());
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        applyBars();
        msm = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        widgetManager = android.appwidget.AppWidgetManager.getInstance(this);
        widgetHost = new android.appwidget.AppWidgetHost(this, 1024);
        loadTiles();
        options3d();
        extras.loadRanges();
        Glass.load(prefs.getString("glass", ""), System.currentTimeMillis());
        startup.created();
        Repair.atStart(this);
        restoreTrack();
        // weather from the last run, until the network answers; the ground takes its colours from it
        Weather cached = Weather.decode(prefs.getString("weatherCache", null));
        if (cached != null && System.currentTimeMillis() - prefs.getLong("weatherCacheAt", 0) < 6 * 3600_000L) lastWeather = cached;
        setContentView(rootView = buildRoot());
        final ViewGroup window = (ViewGroup) findViewById(android.R.id.content);
        window.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() { underPages(window, false);
                if (carTile3d != null) carTile3d.covered(unseen(carTile3d));
                return true; } });
        for (int i = 0; i < window.getChildCount(); i++) base.add(window.getChildAt(i));
        if (b == null) Intro.show(this);
        if (b != null && b.getBoolean("settings")) {
            settings.setVisibility(View.VISIBLE);
            // the page is still where it was
            final int at = b.getInt("settingsAt");
            if (at > 0) settingsBody.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int top, int r, int bottom, int ol, int ot, int or, int ob) {
                    if (bottom == top) return;
                    v.removeOnLayoutChangeListener(this);
                    ((ScrollView) v.getParent()).scrollTo(0, at);
                } });
        }
        if (appCache != null) {
            apps.addAll(appCache);
            refreshShown();
            renderDock();
            grid.post(new Runnable() { @Override public void run() { renderTiles(); } });
        }
        if (appCache == null) loadApps();
        watchNetwork();

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        registerReceiver(headlights, new IntentFilter("com.qf.action.headlight_state"));
        Car.listener = carListener;
        Car.accListener = accListener;
        if (Car.tripStart == 0) {
            Car.loadTrip(prefs.getString("trip", null));
            // the unit was fully off for a while (no "ignition on" heard): that trip is over
            long at = prefs.getLong("tripAt", 0);
            if (at > 0 && System.currentTimeMillis() - at > 30 * 60_000L) { saveJournal(at); Car.resetTrip(); saveTrip(); }
        }
        Car.gearK = prefs.getFloat("gearK", Car.gearK);
        loadTotals();
        Fills.estimateRenewed(prefs);
        Car.fuelCal = prefs.getFloat("fuelCal", 1f);
        Car.register(this);
        OverVolume.start(this);
        Stall.start(getApplicationContext());
        OverVolume.unpack(getApplicationContext());
        Stock.unpack(getApplicationContext());
        OverDoors.start(this);
        ui.postDelayed(new Runnable() { @Override public void run() { OverDoors.warm(); } }, 6000);
        Backcar.onChange = backcarChanged;
        Backcar.start();
        extras.attach();
        startGpsSpeed();
        startObd();
        Esp.onChange = espChange;
        Esp.onMotion = espMotion;
        Esp.onWatch = extras.carWatch;
        Esp.onStart = extras.carStart;
        Esp.onKey = extras.wheelKey;
        Tel.onChange = extras.telChange;
        Esp.start();
        Nav.onChange = navChange;
        Nav.start(ui);
        ui.postDelayed(liviSync, 1000);
        LiviMedia.onChange = liviMedia;
        LiviMedia.start(ui);
        carSharing = Car.enableSharing(this);
        Dash.init(this);
        openDash(getIntent());
    }

    /** a touch on the small picture over CarPlay */
    private void openDash(Intent i) { if (i != null && i.getBooleanExtra("dash", false)) { i.removeExtra("dash"); dashScreen.show(); }
        String w = i == null ? null : i.getStringExtra("wheel");
        if (w != null) { i.removeExtra("wheel"); extras.wheelAct(w); } }

    final Runnable navChange = new Runnable() {
        @Override public void run() { navScreen.watch(Nav.state.active); extras.navWatch(); night.render(); }
    };

    final Runnable liviMedia = new Runnable() { @Override public void run() { livi.mediaChanged(); nowScreen.refresh(); updateProgress(); } };

    final Runnable backcarChanged = new Runnable() { @Override public void run() { renderCar(false); } };

    final Runnable espMotion = new Runnable() { @Override public void run() { updateScene(); radarUi.run(); } };

    /** Light bars flags + immersive sticky full screen (status bar only on swipe). */
    void applyBars() {
        int f = Ui.isLight ? 0x2000 | 0x10 : 0; // light bars
        if (prefs.getBoolean("fullscreen", true))
            f |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        getWindow().getDecorView().setSystemUiVisibility(f);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyBars();
    }

    @Override protected void onResume() {
        super.onResume();
        headlightOn = readHeadlight();
        if (checkTheme()) return;
        Backlight.back(this);
        bindMedia();
        if (System.currentTimeMillis() - weatherAt > WEATHER_EVERY) refreshWeather();
        ui.post(tick);
        if (Bench.active) ui.post(benchTick);
        if (car3d != null) car3d.onResume();
        if (carTile3d != null) carTile3d.onResume();
        resumed = true;
        Dash.nyxVisible = true;
        DashFloat.update();
        ui.postDelayed(new Runnable() { @Override public void run() { extras.offerSummary(false); } }, 1500);
        if (!greeted) { greeted = true; helloWanted = SystemClock.elapsedRealtime(); }
        if (helloWanted > 0) {
            if (SystemClock.elapsedRealtime() - helloWanted < 90_000)
                ui.postDelayed(new Runnable() { @Override public void run() { if (resumed && helloWanted > 0) hello(false); } }, 900);
            else helloWanted = 0;
        }
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
        Dash.nyxVisible = false;
        DashFloat.update();
        ui.removeCallbacks(tick);
        ui.removeCallbacks(benchTick);
        night.hide();      // never left on a dimmed screen behind another app
        if (car3d != null) car3d.onPause();
        if (carTile3d != null) carTile3d.onPause();
    }

    @Override protected void onDestroy() {
        extras.detach();
        ui.removeCallbacks(liviSync);
        unregisterReceiver(packages);
        unregisterReceiver(headlights);
        Car.unregister(this);
        Car.hideVendorDoorPopup(this, false);      // nobody hears the doors any more; put back by the next screen
        if (Backcar.onChange == backcarChanged) Backcar.onChange = null;
        if (isFinishing()) { Obd.stop(); Nav.stop(); LiviMedia.stop(); }
        if (LiviMedia.onChange == liviMedia) LiviMedia.onChange = null;
        if (Nav.onChange == navChange) Nav.onChange = null;
        if (gpsListener != null) {
            try { ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(gpsListener); } catch (Exception ignored) {}
        }
        if (Esp.onChange == espChange) Esp.onChange = null;
        if (Esp.onMotion == espMotion) Esp.onMotion = null;
        if (Esp.onWatch == extras.carWatch) Esp.onWatch = null;
        if (Esp.onStart == extras.carStart) Esp.onStart = null;
        if (Esp.onKey == extras.wheelKey) Esp.onKey = null;
        if (Tel.onChange == extras.telChange) Tel.onChange = null;
        if (Car.listener == carListener) Car.listener = null;
        if (Car.accListener == accListener) Car.accListener = null;
        saveTrip();
        if (netCallback != null) {
            try { ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(netCallback); }
            catch (Exception ignored) {}
        }
        ui.removeCallbacks(trackSave);
        unbindMedia();
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        goHome();
        openDash(i);
    }

    /** what is in the window from the start: anything added later lies over the home */
    private final java.util.Set<View> base = new java.util.HashSet<>();
    private final java.util.List<android.app.Dialog> dialogs = new java.util.ArrayList<>();

    void track(android.app.Dialog d) { dialogs.add(d); }

    /** The home button: whatever is open closes, and the first home screen comes back. */
    void goHome() {
        for (android.app.Dialog d : dialogs) if (d.isShowing()) d.dismiss();
        dialogs.clear();
        night.hide();
        navScreen.hide();
        dashScreen.files.hide();
        dashScreen.hide();
        diag.hide();
        learn.hide();
        canLive.hide();
        nowScreen.hide();
        weatherScreen.hide();
        fills.closeEntry();
        extras.hideSummary();
        showBench(false);
        showDrawer(false);
        showCar(false);
        settingsPage = null;
        showSettings(false);
        ViewGroup window = (ViewGroup) findViewById(android.R.id.content);
        for (int i = window.getChildCount() - 1; i >= 0; i--) {
            View v = window.getChildAt(i);
            if (!base.contains(v) && v.getVisibility() == View.VISIBLE) window.removeViewAt(i);
        }
        menuLayer = null;
        if (editBar.getVisibility() == View.VISIBLE) setEditing(false);
        homes.go(0);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("settings", settings != null && settings.getVisibility() == View.VISIBLE);
        if (settingsBody != null) out.putInt("settingsAt", ((View) settingsBody.getParent()).getScrollY());
    }

    @Override public void onBackPressed() {
        if (night.showing()) { night.back(); return; }
        if (nowScreen.showing()) { nowScreen.hide(); return; }
        if (weatherScreen.showing()) { weatherScreen.hide(); return; }
        if (navScreen.showing()) { navScreen.hide(); return; }
        if (dashScreen.back()) return;
        if (diag.back()) return;
        if (learn.back() || canLive.back()) return;
        if (fills.closeEntry()) return;
        extras.hideSummary();
        extras.hideBanner();
        if (menuLayer != null) { ((ViewGroup) menuLayer.getParent()).removeView(menuLayer); menuLayer = null; return; }
        if (benchLayer != null) { showBench(false); return; }
        if (settings.getVisibility() == View.VISIBLE) {
            if (settingsPage != null && !settingsPage.equals("*")) openPage(null); else showSettings(false);
        }
        else if (editBar.getVisibility() == View.VISIBLE) setEditing(false);
        else if (carPanel.getVisibility() == View.VISIBLE) showCar(false);
        else if (drawer.getVisibility() == View.VISIBLE) showDrawer(false);
    }

    // ------------------------------------------------------------------ day / night theme

    boolean headlightOn;
    int themeTicks;

    final BroadcastReceiver headlights = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            boolean was = headlightOn;
            headlightOn = i.getBooleanExtra("extra_headlight_state", false);
            if (was != headlightOn && Bench.active && Bench.demo < 0) Bench.stop();      // the real switch wins over a forgotten test
            if (checkTheme()) return;
            renderCar(true);
        }
    };

    /** The head unit's MCU publishes the headlight (ILL) state in this property. */
    static boolean readHeadlight() {
        try {
            Process p = Runtime.getRuntime().exec(new String[] { "getprop", "sys.qf.vehicle.headlight_state" });
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String v = r.readLine();
            r.close();
            return "true".equals(v == null ? null : v.trim());
        } catch (Exception e) {
            return false;
        }
    }

    double[] home() {
        return new double[] { prefs.getFloat("lat", 46.58f), prefs.getFloat("lon", 0.34f) };
    }

    long[] sunToday() {
        double[] h = home();
        return Sun.times(h[0], h[1], System.currentTimeMillis());
    }

    boolean wantLight() {
        String mode = prefs.getString("theme", "dark");
        if ("light".equals(mode)) return true;
        if ("lights".equals(mode)) return !headlightOn;
        if ("sensor".equals(mode)) return Esp.lightKnown() ? !Esp.dim() : !headlightOn;
        if ("sun".equals(mode)) {
            long[] t = sunToday();
            long now = System.currentTimeMillis();
            return t != null && now >= t[0] && now < t[1];
        }
        return false;
    }

    /** The theme that follows the weather takes its new colours, when nobody is doing anything. */
    void checkSky() {
        if (Ui.theme == Theme.CIEL && resumed && atHome() && !grid.editing && Heaven.changed(prefs)) recreate();
    }

    /** Rebuilds the screen when the wanted theme changed; returns true if it did. */
    boolean checkTheme() {
        if (wantLight() == Ui.isLight) return false;
        recreate();
        return true;
    }

    String hm(long t) { return android.text.format.DateFormat.format("HH:mm", t).toString(); }

    final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadApps(); }
    };

    final Runnable tick = new Runnable() {
        @Override public void run() {
            updateProgress();
            updateDate();
            updatePlayGlyph();
            if (Lamps.refresh(headlightOn)) renderCar(true);
            updateScene();
            extras.watch();
            night.tick();
            sensorTick();
            homes.tick();
            // the vendor app can forget who it shares the doors with
            if (SystemClock.elapsedRealtime() - sharedAt > 60_000) { sharedAt = SystemClock.elapsedRealtime(); if (!Car.sharingEnabled(MainActivity.this)) carSharing = Car.enableSharing(MainActivity.this); }
            if (carPanel != null && carPanel.getVisibility() == View.VISIBLE) {
                if (System.currentTimeMillis() - batteryAt > 3000) readBattery();
                renderCar(false);
            } else if (!valTiles.isEmpty() || !carTileStats.isEmpty()) {
                if (System.currentTimeMillis() - batteryAt > 3000) readBattery();
                renderCarTileValues();
            }
            if (System.currentTimeMillis() - tripSavedAt > 30_000) saveTrip();
            if (skipFrom != null) dimForSkip();
            if ((++themeTicks % 10 == 0 || "sensor".equals(prefs.getString("theme", "dark"))) && checkTheme()) return;
            if (System.currentTimeMillis() - weatherAt > WEATHER_EVERY) refreshWeather();
            ui.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------------ layout

    View buildRoot() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        if (Ui.wallpaper) root.addView(new Backdrop(this, Ui.backdrop, Ui.scenery, prefs.getInt(Ui.theme.key("backdropTint"), Ui.theme.tint())), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout home = new LinearLayout(this);
        home.setOrientation(LinearLayout.HORIZONTAL);
        int pad = Ui.u(18);
        home.setPadding(pad, pad, pad, pad);
        home.addView(buildDock(), new LinearLayout.LayoutParams(Ui.u(108), -1));

        FrameLayout gridBox = new FrameLayout(this);
        grid = new TileGrid(this);
        grid.listener = gridListener;
        gridBox.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, -1, 1f);
        gl.leftMargin = pad;
        home.addView(gridBox, gl);

        root.addView(home, new FrameLayout.LayoutParams(-1, -1));
        root.addView(homes.buildDots(), new FrameLayout.LayoutParams(-2, pad, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        FrameLayout.LayoutParams ebl = new FrameLayout.LayoutParams(Ui.u(108), -1);
        ebl.setMargins(pad, pad, 0, pad);
        root.addView(buildEditBar(), ebl);
        root.addView(buildDrawer(), new FrameLayout.LayoutParams(-1, -1));
        root.addView(buildCarPanel(), new FrameLayout.LayoutParams(-1, -1));
        root.addView(buildSettings(), new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    View buildDock() {
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setBackground(Ui.card());
        dock.setPadding(0, Ui.u(10), 0, Ui.u(10));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        dockList = new LinearLayout(this);
        dockList.setOrientation(LinearLayout.VERTICAL);
        sv.addView(dockList);
        dock.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        View sep = new View(this);
        sep.setBackgroundColor(Ui.CARD_EDGE);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.u(1)));
        sl.setMargins(Ui.u(22), Ui.u(6), Ui.u(22), Ui.u(6));
        dock.addView(sep, sl);

        final Ui.Glyph car = new Ui.Glyph(this, Ui.Glyph.GEAR, Ui.TEXT, false);
        dockIcons.clear();
        dockIcons.add(car);
        if (Ui.theme.icons() != Theme.BARE) car.tile(0xFFD6467E);
        car.setContentDescription("Voiture et réglages");
        car.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                car.spin();
                int to = prefs.getInt("gearTo", 0);
                if (to == 1) showCar(true); else if (to == 2) showSettings(true); else gearMenu(car);
            }
        });
        car.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { gearMenu(car); return true; }
        });
        LinearLayout.LayoutParams cal = new LinearLayout.LayoutParams(Ui.u(76), Ui.u(76));
        cal.gravity = Gravity.CENTER_HORIZONTAL;
        dock.addView(car, cal);

        if (prefs.getBoolean("nightDock", true)) {
            Ui.Glyph moon = new Ui.Glyph(this, Ui.Glyph.MOON, Ui.TEXT, false);
            if (Ui.theme.icons() != Theme.BARE) moon.tile(0xFF7A5AF0);
            moon.setContentDescription("Mode nuit");
            dockIcons.add(moon);
            moon.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { night.show(false); }
            });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Ui.u(76), Ui.u(76));
            ml.gravity = Gravity.CENTER_HORIZONTAL;
            dock.addView(moon, ml);
        }

        Ui.Glyph all = new Ui.Glyph(this, Ui.Glyph.GRID, Ui.TEXT, false);
        if (Ui.theme.icons() != Theme.BARE) all.tile(0xFF22A9C4);
        all.setContentDescription("Toutes les applications");
        dockIcons.add(all);
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showDrawer(true); }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(Ui.u(76), Ui.u(76));
        al.gravity = Gravity.CENTER_HORIZONTAL;
        dock.addView(all, al);
        return dock;
    }

    /** The clock with its hands; the day beside it when there is room, else in its window. */
    private View buildDial(TileGrid.Tile t) {
        boolean beside = t.w > t.h && t.w >= 3;
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER);
        c.setBackground(Ui.card());
        int e = Ui.u(t.w == 1 || t.h == 1 ? 10 : 16);
        c.setPadding(e, e, e, e);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launch(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)); }
        });
        c.addView(new DialClock(this, !beside), new LinearLayout.LayoutParams(0, -1, beside ? 1.15f : 1));
        date = null;
        if (!beside) return c;
        date = Ui.text(this, Ui.light, t.h == 1 ? 24 : 32, Ui.TEXT);
        date.setSingleLine(false);
        date.setMaxLines(2);
        Fit.whole(date);
        date.setLineSpacing(Ui.u(4), 1f);
        date.setGravity(Gravity.CENTER);
        dateShort = false; dateTwoLines = true;
        updateDate();
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -2, 1);
        dl.leftMargin = Ui.u(8);
        c.addView(date, dl);
        return c;
    }

    View buildClock(TileGrid.Tile t) {
        String sh = shape(t);
        if (Ui.theme.dials()) return buildDial(t);
        if (sh.equals("full")) return buildClock();
        boolean secs = prefs.getBoolean("seconds", false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackground(Ui.card());
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launch(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)); }
        });
        TextClock time = new Fit.Clock(this);
        time.setTypeface(Ui.light);
        time.setTextColor(Ui.TEXT);
        time.setIncludeFontPadding(false);
        time.setGravity(Gravity.CENTER);
        String tf;
        float size;
        TextView d = null;
        if (t.w == 1) {
            // one column: hours above minutes, no date when only one cell high
            c.setPadding(Ui.u(8), Ui.u(12), Ui.u(8), Ui.u(12));
            tf = "HH\nmm";
            size = t.h == 1 ? 54 : 66;
            time.setLineSpacing(-Ui.u(t.h == 1 ? 6 : 2), 1f);
            if (t.h >= 2) { d = Ui.label(this, "", Ui.ACCENT); dateShort = true; }
        } else if (sh.equals("row") && t.w >= 3) {
            // one row, wide: time on the left, date on the right
            c.setOrientation(LinearLayout.HORIZONTAL);
            c.setPadding(Ui.u(28), Ui.u(10), Ui.u(24), Ui.u(10));
            tf = secs ? "HH:mm:ss" : "HH:mm";
            time.setFormat24Hour(tf); time.setFormat12Hour(tf);
            time.setTypeface(Ui.thin);
            time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.u(secs ? 64 : 92) * Ui.room(secs ? "00:00:00" : "00:00", Ui.thin, secs ? 64 : 92, 268));
            c.addView(time);
            date = Ui.text(this, Ui.medium, 19, Ui.ACCENT);
            date.setSingleLine(false);
            date.setMaxLines(2);
            Fit.whole(date);
            date.setLineSpacing(Ui.u(4), 1f);
            dateShort = false; dateTwoLines = true;
            updateDate();
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -2, 1f);
            dl.leftMargin = Ui.u(22);
            c.addView(date, dl);
            return c;
        } else {
            // 2 columns (one or two rows high): short date above the time
            c.setPadding(Ui.u(16), Ui.u(12), Ui.u(16), Ui.u(12));
            tf = secs ? "HH:mm:ss" : "HH:mm";
            size = secs ? (t.h == 1 ? 50 : 56) : (t.h == 1 ? 74 : 88);
            if (t.h >= 2) time.setTypeface(Ui.thin);
            d = Ui.label(this, "", Ui.ACCENT);
            dateShort = true;
        }
        time.setFormat24Hour(tf); time.setFormat12Hour(tf);
        time.setSingleLine(false);
        time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.u(size));
        if (d != null) {
            date = d; dateTwoLines = false;
            date.setGravity(Gravity.CENTER);
            updateDate();
            c.addView(date, new LinearLayout.LayoutParams(-2, -2));
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        if (d != null) tl.topMargin = Ui.u(8);
        c.addView(time, tl);
        return c;
    }

    View buildClock() {
        dateShort = false; dateTwoLines = false;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.card());
        c.setPadding(Ui.u(34), Ui.u(24), Ui.u(30), Ui.u(24));

        date = Ui.label(this, "", Ui.ACCENT);
        updateDate();
        c.addView(date);

        TextClock time = new Fit.Clock(this);
        String tf = prefs.getBoolean("seconds", false) ? "HH:mm:ss" : "HH:mm";
        time.setFormat24Hour(tf);
        time.setFormat12Hour(tf);
        time.setTypeface(Ui.thin);
        time.setTextColor(Ui.TEXT);
        time.setIncludeFontPadding(false);
        time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.u(prefs.getBoolean("seconds", false) ? 100 : 138));
        time.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.u(6);
        c.addView(time, tl);

        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                launch(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));
            }
        });
        return c;
    }

    TextView date;
    boolean dateShort, dateTwoLines;
    final java.text.SimpleDateFormat dateFmt = new java.text.SimpleDateFormat("EEEE d MMMM", Locale.FRANCE);
    final java.text.SimpleDateFormat dateFmtShort = new java.text.SimpleDateFormat("EEE d", Locale.FRANCE);
    final java.text.SimpleDateFormat dateFmtDay = new java.text.SimpleDateFormat("EEEE", Locale.FRANCE);
    final java.text.SimpleDateFormat dateFmtDm = new java.text.SimpleDateFormat("d MMMM", Locale.FRANCE);

    /** Always French, whatever the unit's system language. */
    void updateDate() {
        if (date == null) return;
        java.util.Date now = new java.util.Date();
        if (dateTwoLines) {
            String day = dateFmtDay.format(now);
            date.setText(Character.toUpperCase(day.charAt(0)) + day.substring(1) + "\n" + dateFmtDm.format(now));
        } else date.setText((dateShort ? dateFmtShort : dateFmt).format(now).replace(".", ""));
    }

    boolean weatherShort;
    WeatherView weatherTile;
    final WeatherScreen weatherScreen = new WeatherScreen(this);

    View buildWeather(TileGrid.Tile t) {
        String sh = shape(t);
        if (Ui.weatherLook != Vista.PLAIN) return weatherTile = new WeatherView(this, false, null);
        weatherShort = !sh.equals("full");
        if (sh.equals("full")) return buildWeather();
        wSun = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);   // not shown in the small layouts
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackground(Ui.card());
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { wDesc.setText("Mise à jour…"); refreshWeather(); }
        });
        wCity = Ui.label(this, "Météo", Ui.TEXT_2);
        wDesc = Ui.text(this, Ui.medium, 20, Ui.TEXT);
        wDesc.setText("…");
        wRange = Ui.text(this, Ui.regular, 17, Ui.TEXT_2);
        if (t.w == 1) {
            // one column: big temperature, description and min/max below, all centred
            c.setPadding(Ui.u(8), Ui.u(12), Ui.u(8), Ui.u(12));
            wTemp = Ui.text(this, Ui.light, t.h == 1 ? 54 : 60, Ui.TEXT);
            wTemp.setText("--°");
            c.addView(wTemp);
            Ui.size(wRange, 16);
            wRange.setGravity(Gravity.CENTER);
            if (t.h >= 2) {
                Ui.size(wDesc, 17);
                wDesc.setSingleLine(false);
                wDesc.setMaxLines(3);
                wDesc.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
                dl.topMargin = Ui.u(10);
                c.addView(wDesc, dl);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = Ui.u(8);
            c.addView(wRange, rl);
            return c;
        }
        if (sh.equals("row")) {
            // one row: temperature then text, the whole centred like the clock
            c.setOrientation(LinearLayout.HORIZONTAL);
            c.setGravity(Gravity.CENTER);
            c.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(10));
            wTemp = Ui.text(this, Ui.light, t.w >= 3 ? 74 : 64, Ui.TEXT);
            wTemp.setText("--°");
            c.addView(wTemp);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            if (t.w >= 3) {
                weatherShort = false;
                col.addView(wCity);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
                dl.topMargin = Ui.u(8);
                col.addView(wDesc, dl);
            } else {
                wDesc = Ui.snug(this, Ui.medium, 18, Ui.TEXT);
                wDesc.setText("…");
                Ui.size(wDesc, 18);
                wDesc.setSingleLine(false);
                wDesc.setMaxLines(2);
                // its own width: match_parent would squeeze it to the width of the min/max line
                col.addView(wDesc, new LinearLayout.LayoutParams(-2, -2));
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
            rl.topMargin = Ui.u(6);
            col.addView(wRange, rl);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.leftMargin = Ui.u(16);
            c.addView(col, cl);
            return c;
        }
        // 2 x 2 (or 2 x 3-4): stacked
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(26), Ui.u(18), Ui.u(20), Ui.u(18));
        c.addView(wCity);
        wTemp = Ui.text(this, Ui.light, 84, Ui.TEXT);
        wTemp.setText("--°");
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.u(6);
        c.addView(wTemp, tl);
        wDesc.setSingleLine(false);
        wDesc.setMaxLines(2);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
        dl.topMargin = Ui.u(10);
        c.addView(wDesc, dl);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = Ui.u(8);
        c.addView(wRange, rl);
        return c;
    }

    View buildWeather() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.card());
        c.setPadding(Ui.u(34), Ui.u(20), Ui.u(30), Ui.u(20));

        wCity = Ui.label(this, "Météo", Ui.TEXT_2);
        c.addView(wCity);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        wTemp = Ui.text(this, Ui.light, 78, Ui.TEXT);
        wTemp.setText("--°");
        row.addView(wTemp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        wDesc = Ui.text(this, Ui.medium, 21, Ui.TEXT);
        wDesc.setText("Chargement…");
        wRange = Ui.text(this, Ui.regular, 18, Ui.TEXT_2);
        col.addView(wDesc);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.u(8);
        col.addView(wRange, rl);
        wSun = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);
        LinearLayout.LayoutParams sl2 = new LinearLayout.LayoutParams(-2, -2);
        sl2.topMargin = Ui.u(6);
        col.addView(wSun, sl2);
        long[] st = sunToday();
        if (st != null) wSun.setText("Lever " + hm(st[0]) + "   ·   coucher " + hm(st[1]));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        cl.leftMargin = Ui.u(22);
        row.addView(col, cl);
        LinearLayout.LayoutParams rowl = new LinearLayout.LayoutParams(-1, -2);
        rowl.topMargin = Ui.u(8);
        c.addView(row, rowl);

        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { wDesc.setText("Mise à jour…"); refreshWeather(); }
        });
        return c;
    }

    Waveform mediaWave;
    Pane mediaPane;
    private Bitmap tintOf;
    private int tint;

    /** The most vivid colour of a cover, made light enough (or dark enough) to be seen; 0 when it is grey. */
    static int vivid(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 12, 12, true);
        float[] h = new float[3];
        float best = 0.18f;
        int c = 0;
        for (int i = 0; i < 144; i++) {
            android.graphics.Color.colorToHSV(s.getPixel(i % 12, i / 12), h);
            float v = h[1] * (0.3f + 0.7f * h[2]);
            if (h[2] > 0.18f && v > best) { best = v; c = android.graphics.Color.HSVToColor(new float[] { h[0], Math.min(0.72f, h[1]), Ui.isLight ? 0.70f : 0.95f }); }
        }
        return c;
    }

    /** The player takes a little of the cover's colour. */
    private void tintMedia(Bitmap cover) {
        if (mediaWave == null && mediaPane == null && Ui.theme.play() == Theme.RING) return;
        if (cover != tintOf) { tintOf = cover; tint = cover == null || Ui.theme.glow() == 0 ? 0 : vivid(cover); }
        boolean takes = Ui.theme.takesCover();
        if (mediaWave != null) mediaWave.tint(tint == 0 || !takes ? Ui.ACCENT : tint);
        if (mediaPane != null) mediaPane.glow(tint);
        if (playBtn != null) playBtn.disc(takes ? tint : 0);
    }

    private final List<Ui.Glyph> dockIcons = new ArrayList<>();
    private Bitmap coverNow, coverSeen;
    private int coverColour;

    /** The colour of the cover of what plays; 0 when there is none, or a grey one. */
    int coverTint() {
        Bitmap b = coverNow != null ? coverNow : LiviMedia.cover;
        if (b != coverSeen) { coverSeen = b; coverColour = b == null ? 0 : vivid(b); }
        return coverColour;
    }

    private static Bitmap cover(MediaMetadata md) {
        if (md == null) return null;
        Bitmap b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        return b != null ? b : md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
    }

    View buildMedia() { return buildMedia(false); }

    View buildMedia(boolean compact) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card());
        if (Ui.theme.wave && !Ui.theme.mono && ((android.graphics.drawable.LayerDrawable) c.getBackground()).getDrawable(0) instanceof Pane)
            mediaPane = (Pane) ((android.graphics.drawable.LayerDrawable) c.getBackground()).getDrawable(0);
        int p = Ui.u(30);
        c.setPadding(p, Ui.u(26), p, Ui.u(22));

        mediaSource = Ui.label(this, "En lecture", Ui.TEXT_2);
        c.addView(mediaSource);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout artBox = new FrameLayout(this);
        GradientDrawableHolder.bg(artBox);
        Ui.roundClip(artBox, Ui.u(18));
        art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artBox.addView(art, new FrameLayout.LayoutParams(-1, -1));
        artPlaceholder = new Ui.Glyph(this, Ui.Glyph.NOTE, Ui.TEXT_3, false);
        artBox.addView(artPlaceholder, new FrameLayout.LayoutParams(-1, -1));
        artBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openMediaApp(); }
        });
        // on a narrow one the cover leaves the buttons their place
        boolean narrow = compact && mediaW - (mediaH - Ui.u(48)) < Ui.u(66 + 226);
        int artSize = compact ? Math.max(Ui.u(60), Math.min(mediaH - Ui.u(48), mediaW - Ui.u(66 + (narrow ? 188 : 226)))) : Math.min(Ui.u(270), Math.max(Ui.u(80), mediaH - Ui.u(340)));
        mid.addView(artBox, new LinearLayout.LayoutParams(artSize, artSize));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        mediaTitle = Ui.text(this, Ui.semibold, 40, Ui.TEXT);
        mediaTitle.setSingleLine(false);
        mediaTitle.setMaxLines(2);
        mediaTitle.setLineSpacing(0, 1.05f);
        mediaArtist = Ui.text(this, Ui.regular, 25, Ui.TEXT_2);
        mediaArtist.setSingleLine(false);
        mediaArtist.setMaxLines(1);
        mediaAlbum = Ui.text(this, Ui.regular, 19, Ui.TEXT_ALBUM);
        info.addView(mediaTitle);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = Ui.u(12);
        info.addView(mediaArtist, al);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = Ui.u(8);
        info.addView(mediaAlbum, bl);

        mediaAction = Ui.text(this, Ui.medium, 19, Ui.ON_ACCENT);
        mediaAction.setBackground(Ui.pill(Ui.ACCENT, 0));
        mediaAction.setPadding(Ui.u(26), Ui.u(14), Ui.u(26), Ui.u(14));
        LinearLayout.LayoutParams actl = new LinearLayout.LayoutParams(-2, -2);
        actl.topMargin = Ui.u(24);
        info.addView(mediaAction, actl);

        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, -2, 1f);
        il.leftMargin = Ui.u(compact ? 22 : 30);
        mid.addView(info, il);
        if (!compact) c.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1f));

        // progress
        LinearLayout prog = new LinearLayout(this);
        prog.setOrientation(LinearLayout.HORIZONTAL);
        prog.setGravity(Gravity.CENTER_VERTICAL);
        mediaElapsed = Ui.text(this, Ui.medium, 15, Ui.TEXT_2);
        mediaDuration = Ui.text(this, Ui.medium, 15, Ui.TEXT_2);
        mediaProgress = new Ui.Progress(this);
        // same width on both sides: the bar is centred under the play button
        mediaElapsed.setMinWidth(Ui.u(42)); mediaDuration.setMinWidth(Ui.u(42));
        prog.addView(mediaElapsed, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, Ui.u(4), 1f);
        pl.leftMargin = pl.rightMargin = Ui.u(12);
        if (Ui.theme.trace() != Theme.LINE) {
            mediaWave = new Waveform(this);
            pl.height = Ui.u(compact ? 26 : 38);
            prog.addView(mediaWave, pl);
        } else prog.addView(mediaProgress, pl);
        mediaDuration.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        mediaElapsed.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        prog.addView(mediaDuration, new LinearLayout.LayoutParams(-2, -2));
        mediaProgressRow = prog;
        if (!compact) c.addView(prog, new LinearLayout.LayoutParams(-1, -2));

        // controls
        LinearLayout ctl = new LinearLayout(this);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        ctl.setGravity(Gravity.CENTER);
        Ui.Glyph prev = new Ui.Glyph(this, Ui.Glyph.PREV, Ui.TEXT, false);
        playBtn = new Ui.Glyph(this, Ui.Glyph.PLAY, Ui.TEXT, true);
        Ui.Glyph next = new Ui.Glyph(this, Ui.Glyph.NEXT, Ui.TEXT, false);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { skip(false); }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { skip(true); }
        });
        playBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlay(); }
        });
        int small = Ui.u(narrow ? 54 : compact ? 60 : 84), big = Ui.u(narrow ? 64 : compact ? 70 : 96), gap = Ui.u(narrow ? 8 : compact ? 18 : 40);
        ctl.addView(prev, new LinearLayout.LayoutParams(small, small));
        LinearLayout.LayoutParams pbl = new LinearLayout.LayoutParams(big, big);
        pbl.leftMargin = pbl.rightMargin = gap;
        ctl.addView(playBtn, pbl);
        ctl.addView(next, new LinearLayout.LayoutParams(small, small));
        mediaControls = ctl;
        if (compact) {
            // art on the left, title + controls on the right
            c.setPadding(Ui.u(22), Ui.u(22), Ui.u(22), Ui.u(22));
            c.removeView(mediaSource);
            mediaTitle.setMaxLines(1);
            Ui.size(mediaTitle, 30);
            mediaAlbum.setVisibility(View.GONE);
            info.addView(mediaSource, 0);
            ((LinearLayout.LayoutParams) mediaAction.getLayoutParams()).topMargin = Ui.u(12);
            LinearLayout.LayoutParams cl2 = new LinearLayout.LayoutParams(-1, -2);
            cl2.topMargin = Ui.u(8);
            info.addView(ctl, cl2);
            LinearLayout.LayoutParams pg2 = new LinearLayout.LayoutParams(-1, -2);
            pg2.topMargin = Ui.u(6);
            info.addView(prog, pg2);
            // where the tile is too low for it, none rather than a slice of it
            prog.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) { v.setAlpha(b - t < Ui.u(18) ? 0 : 1); } });
            ((LinearLayout.LayoutParams) mediaTitle.getLayoutParams()).topMargin = Ui.u(8);
            c.addView(mid, new LinearLayout.LayoutParams(-1, -1));
        } else {
            LinearLayout.LayoutParams ctll = new LinearLayout.LayoutParams(-1, -2);
            ctll.topMargin = Ui.u(10);
            c.addView(ctl, ctll);
        }

        renderMedia();
        return c;
    }

    /** Tiny holder to keep the art placeholder background in one place. */
    static final class GradientDrawableHolder {
        static void bg(View v) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(Ui.ART_BG);
            g.setCornerRadius(Ui.r(18));
            v.setBackground(g);
        }
    }

    View buildDrawer() {
        drawer = new FrameLayout(this);
        Ui.page(drawer);
        drawer.setVisibility(View.GONE);
        drawer.setClickable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(26), Ui.u(40), 0);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, Ui.light, 40, Ui.TEXT);
        title.setText("Applications");
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView gear = Ui.text(this, Ui.medium, 18, Ui.TEXT);
        gear.setText("Réglages");
        gear.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        gear.setPadding(Ui.u(26), Ui.u(12), Ui.u(26), Ui.u(12));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(true); }
        });
        LinearLayout.LayoutParams gl0 = new LinearLayout.LayoutParams(-2, -2);
        gl0.leftMargin = Ui.u(28);
        if (prefs.getInt("gearTo", 0) != 0) head.addView(gear, gl0);       // else they are behind the gear of the dock
        TextView close = Ui.text(this, Ui.medium, 18, Ui.TEXT);
        close.setText("Fermer");
        close.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        close.setPadding(Ui.u(26), Ui.u(12), Ui.u(26), Ui.u(12));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showDrawer(false); }
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = Ui.u(28);
        head.addView(close, cl);
        col.addView(head);

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(Ui.u(150));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(Ui.u(8));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setVerticalScrollBarEnabled(false);
        grid.setPadding(0, Ui.u(20), 0, Ui.u(20));
        grid.setClipToPadding(false);
        drawerAdapter = new AppAdapter();
        grid.setAdapter(drawerAdapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                open(shown.get(pos));
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                appMenu(v, shown.get(pos));
                return true;
            }
        });
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, 0, 1f);
        gl.topMargin = Ui.u(10);
        col.addView(grid, gl);
        drawer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        return drawer;
    }

    void showDrawer(boolean show) {
        if (drawer == null || (drawer.getVisibility() == View.VISIBLE) == show) return;
        if (show) {
            drawer.setAlpha(0f);
            drawer.setTranslationY(Ui.u(30));
            drawer.setVisibility(View.VISIBLE);
            drawer.animate().alpha(1f).translationY(0).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            drawer.animate().alpha(0f).translationY(Ui.u(30)).setDuration(140).withEndAction(new Runnable() {
                @Override public void run() { drawer.setVisibility(View.GONE); }
            }).start();
        }
    }


    // ------------------------------------------------------------------ car (CAN data)

    boolean carSharing;
    FrameLayout carPanel;
    Car.TopView carTop, carTileTop;
    TextView carStatus, carTileSpeed, carTileText, carEngineMsg;
    Gauge carGauge;
    Stat stGear, stFuel, stWater, stIntake, stBoost, stLoad, stAir, stRail, stDoors, stBatt, stLights,
            stTripKm, stTripTime, stTripAvg, stTripMax, stTripFuel, stTank, vTank;
    TextView tankNote, vTankNote;
    Ui.Progress tankBar, vTankBar;

    /** A figure: small caps label, big value, small unit next to it. */
    static final class Stat {
        LinearLayout root; TextView label, v, unit;
        /** Label and figure centred in the cell, as on the clock tile. */
        void centre() {
            root.setGravity(Gravity.CENTER_HORIZONTAL);
            label.setGravity(Gravity.CENTER_HORIZONTAL);     // it is as wide as the cell
            label.setPadding(0, 0, 0, 0);
            ((View) v.getParent()).setPadding(0, 0, 0, 0);
            ((LinearLayout) v.getParent()).setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        }
        void set(String value, String u) { set(value, u, Ui.TEXT); }
        void set(String value, String u, int color) {
            v.setText(value); v.setTextColor(color);
            unit.setText(u == null ? "" : u);
            unit.setVisibility(u == null || u.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    Stat stat(String label, float size) {
        Stat s = new Stat();
        s.root = new LinearLayout(this);
        s.root.setOrientation(LinearLayout.VERTICAL);
        s.label = Ui.label(this, label, Ui.TEXT_2);
        Ui.size(s.label, 13);
        s.label.setPadding(0, 0, Ui.u(6), 0);
        s.root.addView(s.label);
        LinearLayout vr = new Fit.Pair(this);
        vr.setGravity(Gravity.BOTTOM);
        s.v = Ui.text(this, size >= 28 ? Ui.light : Ui.medium, size, Ui.TEXT);
        if (size < 28) s.v.setSingleLine(false);
        if (size < 28) s.v.setMaxLines(2);
        vr.addView(s.v);
        s.unit = Ui.text(this, Ui.medium, Math.max(13, size * 0.38f), Ui.TEXT_2);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
        ul.leftMargin = Ui.u(5); ul.bottomMargin = Ui.u(size * 0.1f);
        vr.addView(s.unit, ul);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-1, -2);
        vl.topMargin = Ui.u(size >= 28 ? 4 : 8);
        vr.setPadding(0, 0, Ui.u(4), 0);       // the next one stands clear
        s.root.addView(vr, vl);
        s.set("--", "");
        return s;
    }

    final Runnable espChange = new Runnable() { @Override public void run() { renderCar(false); } };

    final Car.Listener carListener = new Car.Listener() {
        @Override public void onCarChanged(boolean doorsChanged) {
            renderCar(doorsChanged);
            speedVolume();
            extras.watch();
            // also saved while another app is in front: the power can be cut at any time
            if (System.currentTimeMillis() - tripSavedAt > 30_000) saveTrip();
        }
    };

    final Car.AccListener accListener = new Car.AccListener() {
        @Override public void onAcc(boolean on) {
            track.cut(SystemClock.elapsedRealtime());
            if (on) {
                startup.ignitionOn(prefs.getLong("accOffAt", 0));
                if (Boot.longEnough(System.currentTimeMillis(), prefs.getLong("accOffAt", 0))) LiviLink.send(prefs, "car", null);
                carSharing = Car.enableSharing(MainActivity.this);
                // a new trip unless the car was only stopped for a short while (fuel, shop)
                long off = prefs.getLong("accOffAt", 0);
                if (off > 0 && System.currentTimeMillis() - off > 30 * 60_000L) {
                    Car.resetTrip();
                    Extras.alerts.reset();
                    extras.offerSummary(true);
                }
                Obd.kick();   // reconnect right away instead of waiting for the back-off
                hello(false);
            } else {
                startup.ignitionOff();
                prefs.edit().putLong("accOffAt", System.currentTimeMillis()).apply();
                saveJournal();
                saveTrip();
                setSpeedVolume(0);
            }
        }
    };

    long tripSavedAt;

    /** Kept as text: a float would lose metres after some thousands of kilometres. */
    void loadTotals() {
        Car.totalKm = Math.max(Car.totalKm, number("totalKm"));
        Car.estKm = Math.max(Car.estKm, number("estKm"));
        Car.estL = Math.max(Car.estL, number("estL"));
    }

    private double number(String key) {
        try { return Double.parseDouble(prefs.getString(key, "0")); } catch (NumberFormatException e) { return 0; }
    }

    void saveTrip() {
        tripSavedAt = System.currentTimeMillis();
        prefs.edit().putString("trip", Car.tripState()).putLong("tripAt", tripSavedAt).putString("totalKm", String.valueOf(Car.totalKm)).putString("estKm", String.valueOf(Car.estKm)).putString("estL", String.valueOf(Car.estL)).putFloat("gearK", Car.gearK).apply();
    }

    // ---- speed dependent volume: the vendor framework adds sys.qf.speed_volume_level to the
    // media volume when it gets com.qf.action.VOLUME_COMPENSATED_CONTROL (the user volume is untouched).

    int speedVolLevel = -1;
    static final int[][] SPEED_VOL = {   // km/h thresholds for +1, +2, +3 ... per mode
            {}, { 70, 110 }, { 50, 80, 110 }, { 40, 70, 100, 130 } };
    static final String[] SPEED_VOL_NAMES = { "Non", "Léger", "Moyen", "Fort" };

    void speedVolume() {
        int mode = prefs.getInt("speedVol", 0);
        if (mode <= 0 || mode >= SPEED_VOL.length) { if (speedVolLevel > 0) setSpeedVolume(0); return; }
        if (System.currentTimeMillis() - Car.speedAt() > CAR_STALE) return;
        int[] th = SPEED_VOL[mode];
        int cur = Math.max(0, speedVolLevel), v = Car.speed;
        // up as soon as a threshold is passed, down only 8 km/h below it (no pumping around a limit)
        int up = 0;
        for (int t : th) if (v >= t) up++;
        int down = 0;
        for (int t : th) if (v >= t - 8) down++;
        int lvl = up > cur ? up : (down < cur ? down : cur);
        if (lvl != speedVolLevel) setSpeedVolume(lvl);
    }

    void setSpeedVolume(final int lvl) {
        speedVolLevel = lvl;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Runtime.getRuntime().exec(new String[] { "setprop", "sys.qf.speed_volume_level", String.valueOf(lvl) }).waitFor();
                } catch (Exception ignored) {}
                sendBroadcast(new Intent("com.qf.action.VOLUME_COMPENSATED_CONTROL"));
            }
        }).start();
    }

    View carCard(String title, View content) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card());
        c.setPadding(Ui.u(24), Ui.u(16), Ui.u(22), Ui.u(16));
        c.addView(Ui.label(this, title, Ui.TEXT_2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.u(10);
        c.addView(content, lp);
        return c;
    }

    View buildCarPanel() {
        carPanel = new FrameLayout(this);
        Ui.page(carPanel);
        carPanel.setVisibility(View.GONE);
        carPanel.setClickable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(32), Ui.u(18), Ui.u(32), Ui.u(18));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, Ui.light, 36, Ui.TEXT);
        title.setText("Voiture");
        head.addView(title);
        // tabs: big 3D view / dashboard / live curves / trip journal
        String[] tn = { "Vue", "Tableau", "Courbes", "Journal", "Essais", "Pleins" };
        carTabs = !Ui.theme.rail ? null : new Segments(this, tn, carTab, 16, Ui.u(18), Ui.u(8), new Segments.Pick() {
            @Override public void pick(int which) { selectCarTab(which); } });
        LinearLayout tabs = carTabs != null ? carTabs : new LinearLayout(this);
        if (carTabs == null) {
            tabs.setBackground(Ui.pill(0, Ui.PILL_EDGE));
            tabs.setPadding(Ui.u(4), Ui.u(4), Ui.u(4), Ui.u(4));
        }
        carTabBtn = carTabs != null ? carTabs.buttons() : new TextView[tn.length];
        for (int i = 0; carTabs == null && i < tn.length; i++) {
            final int idx = i;
            TextView tb = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
            tb.setText(tn[i]);
            tb.setPadding(Ui.u(18), Ui.u(8), Ui.u(18), Ui.u(8));
            tb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectCarTab(idx); }
            });
            carTabBtn[i] = tb;
            tabs.addView(tb);
        }
        LinearLayout.LayoutParams tbl = new LinearLayout.LayoutParams(-2, -2);
        tbl.leftMargin = Ui.u(24);
        head.addView(tabs, tbl);
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView close = Ui.text(this, Ui.medium, 16, Ui.TEXT);
        close.setText("Fermer");
        close.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        close.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(10));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCar(false); }
        });
        TextView dbg = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
        dbg.setText("Données");
        dbg.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        dbg.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(10));
        dbg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCarDebug(); }
        });
        LinearLayout.LayoutParams dbl = new LinearLayout.LayoutParams(-2, -2);
        dbl.rightMargin = Ui.u(10);
        TextView dtc = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
        dtc.setText("Défauts");
        dtc.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        dtc.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(10));
        dtc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showDtc(); }
        });
        LinearLayout.LayoutParams dtl = new LinearLayout.LayoutParams(-2, -2);
        dtl.rightMargin = Ui.u(10);
        head.addView(dtc, dtl);
        head.addView(dbg, dbl);
        head.addView(close);
        col.addView(head);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, 0, 1f);
        bl.topMargin = Ui.u(14);
        carPages = new FrameLayout(this);
        col.addView(carPages, bl);
        carPages.addView(buildCarVue(), new FrameLayout.LayoutParams(-1, -1));
        carPages.addView(body, new FrameLayout.LayoutParams(-1, -1));
        carPages.addView(buildCarCurves(), new FrameLayout.LayoutParams(-1, -1));
        carPages.addView(buildCarLog(), new FrameLayout.LayoutParams(-1, -1));
        carPages.addView(extras.buildPage(), new FrameLayout.LayoutParams(-1, -1));
        carPages.addView(fills.buildPage(), new FrameLayout.LayoutParams(-1, -1));

        // left: top view of the car
        FrameLayout topBox = new FrameLayout(this);
        topBox.setBackground(Ui.card());
        carTop = new Car.TopView(this);
        topBox.addView(carTop, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.addView(topBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        body.addView(leftCol, new LinearLayout.LayoutParams(Ui.u(380), -1));

        // right: values (scrolls if the screen is short)
        ScrollView rsv = new ScrollView(this);
        rsv.setVerticalScrollBarEnabled(false);
        rsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rsv.setFillViewport(true);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        rsv.addView(right, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -1, 1f);
        rl.leftMargin = Ui.u(16);
        body.addView(rsv, rl);
        int gap = Ui.u(12);

        // row 1: cluster (rpm gauge with speed inside) + gear / consumption column
        LinearLayout cluster = new LinearLayout(this);
        cluster.setBackground(Ui.card());
        cluster.setPadding(Ui.u(14), Ui.u(10), Ui.u(26), Ui.u(10));
        cluster.setGravity(Gravity.CENTER_VERTICAL);
        carGauge = new Gauge(this);
        cluster.addView(carGauge, new LinearLayout.LayoutParams(0, Ui.u(186), 1.25f));
        View sep = new View(this);
        sep.setBackgroundColor(Ui.CARD_EDGE);
        LinearLayout.LayoutParams sepl = new LinearLayout.LayoutParams(Math.max(1, Ui.u(1)), Ui.u(130));
        sepl.leftMargin = Ui.u(10); sepl.rightMargin = Ui.u(26);
        cluster.addView(sep, sepl);
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        stGear = stat("Rapport", 52);
        side.addView(stGear.root);
        stFuel = stat("Conso ≈", 34);
        LinearLayout.LayoutParams sfl = new LinearLayout.LayoutParams(-1, -2);
        sfl.topMargin = Ui.u(12);
        side.addView(stFuel.root, sfl);
        cluster.addView(side, new LinearLayout.LayoutParams(0, -2, 1f));
        right.addView(cluster, new LinearLayout.LayoutParams(-1, -2));

        // fuel in the tank
        LinearLayout tank = new LinearLayout(this);
        tank.setBackground(Ui.card());
        tank.setPadding(Ui.u(26), Ui.u(12), Ui.u(22), Ui.u(12));
        tank.setGravity(Gravity.CENTER_VERTICAL);
        stTank = stat("Carburant", 30);
        tank.setOnClickListener(tankTap);
        tank.addView(stTank.root, new LinearLayout.LayoutParams(Ui.u(170), -2));
        LinearLayout tb = new LinearLayout(this);
        tb.setOrientation(LinearLayout.VERTICAL);
        tankNote = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
        tb.addView(tankNote);
        tankBar = new Ui.Progress(this);
        LinearLayout.LayoutParams tbl2 = new LinearLayout.LayoutParams(-1, Ui.u(6));
        tbl2.topMargin = Ui.u(12);
        tb.addView(tankBar, tbl2);
        tank.addView(tb, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams tkl = new LinearLayout.LayoutParams(-1, -2);
        tkl.topMargin = gap;
        right.addView(tank, tkl);

        // row 2: engine, 3 x 2 grid of figures
        LinearLayout eng = new LinearLayout(this);
        eng.setOrientation(LinearLayout.VERTICAL);
        eng.setBackground(Ui.card());
        eng.setPadding(Ui.u(26), Ui.u(14), Ui.u(22), Ui.u(14));
        LinearLayout eh = new LinearLayout(this);
        eh.setGravity(Gravity.CENTER_VERTICAL);
        eh.addView(Ui.label(this, "Moteur", Ui.TEXT_2), new LinearLayout.LayoutParams(0, -2, 1f));
        carEngineMsg = Ui.text(this, Ui.medium, 15, Ui.TEXT_3);
        eh.addView(carEngineMsg);
        eng.addView(eh);
        stWater = stat("Eau", 30); stIntake = stat("Admission", 30); stBoost = stat("Turbo", 30);
        stLoad = stat("Charge", 30); stAir = stat("Air", 30); stRail = stat("Rampe", 30);
        Stat[][] grid = { { stWater, stIntake, stBoost }, { stLoad, stAir, stRail } };
        for (int i = 0; i < grid.length; i++) {
            LinearLayout gr = new LinearLayout(this);
            for (Stat st : grid[i]) gr.addView(st.root, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams grl = new LinearLayout.LayoutParams(-1, -2);
            grl.topMargin = Ui.u(i == 0 ? 8 : 12);
            eng.addView(gr, grl);
        }
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
        el.topMargin = gap;
        right.addView(eng, el);

        // row 3: doors | battery | lights
        LinearLayout row3 = new LinearLayout(this);
        stDoors = stat("Ouvertures", 22);
        stBatt = stat("Batterie", 22);
        stLights = stat("Feux", 22);
        Stat[] r3 = { stDoors, stBatt, stLights };
        float[] wts = { 1.35f, 1f, 1.15f };
        for (int i = 0; i < r3.length; i++) {
            r3[i].root.setBackground(Ui.card());
            r3[i].root.setPadding(Ui.u(22), Ui.u(12), Ui.u(16), Ui.u(14));
            r3[i].v.setMaxLines(1);
            r3[i].v.setTypeface(Ui.medium);
            LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, -1, wts[i]);
            if (i > 0) l3.leftMargin = gap;
            row3.addView(r3[i].root, l3);
        }
        LinearLayout.LayoutParams r3l = new LinearLayout.LayoutParams(-1, -2);
        r3l.topMargin = gap;
        right.addView(row3, r3l);

        // row 4: trip
        LinearLayout trip = new LinearLayout(this);
        trip.setOrientation(LinearLayout.VERTICAL);
        trip.setBackground(Ui.card());
        trip.setPadding(Ui.u(24), Ui.u(14), Ui.u(16), Ui.u(16));
        LinearLayout th = new LinearLayout(this);
        th.setGravity(Gravity.CENTER_VERTICAL);
        th.addView(Ui.label(this, "Trajet", Ui.TEXT_2), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView reset = Ui.text(this, Ui.medium, 14, Ui.TEXT_2);
        reset.setText("Remise à zéro");
        reset.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        reset.setPadding(Ui.u(16), Ui.u(7), Ui.u(16), Ui.u(7));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveJournal(); Car.resetTrip(); saveTrip(); renderCar(false); }
        });
        th.addView(reset);
        trip.addView(th);
        LinearLayout tr = new LinearLayout(this);
        stTripKm = stat("Distance", 28); stTripTime = stat("Durée", 28); stTripAvg = stat("Moyenne", 28);
        stTripMax = stat("Max", 28); stTripFuel = stat("Conso ≈", 28);
        for (Stat st : new Stat[] { stTripKm, stTripTime, stTripAvg })
            tr.addView(st.root, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams trl0 = new LinearLayout.LayoutParams(-1, -2);
        trl0.topMargin = Ui.u(10);
        trip.addView(tr, trl0);
        LinearLayout tr2 = new LinearLayout(this);
        tr2.addView(stTripMax.root, new LinearLayout.LayoutParams(0, -2, 1f));
        tr2.addView(stTripFuel.root, new LinearLayout.LayoutParams(0, -2, 2f));
        LinearLayout.LayoutParams trl2 = new LinearLayout.LayoutParams(-1, -2);
        trl2.topMargin = Ui.u(14);
        trip.addView(tr2, trl2);
        LinearLayout.LayoutParams trl = new LinearLayout.LayoutParams(-1, -2);
        trl.topMargin = gap;
        leftCol.addView(trip, trl);

        carStatus = Ui.text(this, Ui.regular, 13, Ui.TEXT_3);
        carStatus.setSingleLine(false);
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(-1, -2);
        stl.topMargin = gap; stl.leftMargin = Ui.u(8);
        right.addView(carStatus, stl);

        carPanel.addView(col, new FrameLayout.LayoutParams(-1, -1));
        selectCarTab(prefs.getInt("carTab", 0));
        return carPanel;
    }


    // ------------------------------------------------------------------ car panel: tabs
    FrameLayout carPages;
    TextView[] carTabBtn;
    private Segments carTabs;
    Car3DView car3d, carTile3d;
    Stat vSpeed, vGear, vRpm, vWater, vBatt, vFuel, vBoost;
    TextView vChips;
    Stat cBoostNow, cBoostMax, cRpmNow, cRpmMax, cSpeedMax, cWaterNow;
    Chart chBoost, chRpm, chSpeed;
    LinearLayout logList;
    Chart logChart;
    TextView logTitle;
    Stat lKm, lDur, lAvg, lMax, lFuel;
    int carTab;

    void selectCarTab(int i) {
        if (carPages == null) return;
        if (i < 0 || i >= carPages.getChildCount()) i = 0;
        int side = Ui.theme.rail ? Integer.signum(i - carTab) : 0;
        carTab = i;
        prefs.edit().putInt("carTab", i).apply();
        for (int k = 0; k < carPages.getChildCount(); k++) carPages.getChildAt(k).setVisibility(k == i ? View.VISIBLE : View.GONE);
        if (carTabs != null) carTabs.select(i, null);
        else for (int k = 0; k < carTabBtn.length; k++) {
            boolean on = k == i;
            carTabBtn[k].setTextColor(on ? Ui.ON_ACCENT : Ui.TEXT_2);
            carTabBtn[k].setBackground(on ? Ui.pill(Ui.ACCENT, 0) : null);
        }
        if (i > 0) Motion.from(carPages.getChildAt(i), side);      // not the 3D view: a surface doesn't follow
        if (i == 3) fillCarLog();
        if (i == 4) extras.fillPage();
        if (i == 5) fills.fillPage();
        renderCar(true);
    }

    /** Tab 1: the car in 3D, big, with the essentials on the side. */
    View buildCarVue() {
        LinearLayout row = new LinearLayout(this);
        FrameLayout box = new FrameLayout(this);
        box.setBackground(Ui.ground3d() == 0 ? Ui.card() : Ui.card3d());
        int inset = Ui.u(3);
        box.setPadding(inset, Ui.u(26), inset, Ui.u(26));
        box.setClipToPadding(false);      // the two lines of text sit in the padding, above and below the 3D surface
        car3d = new Car3DView(this, Ui.ground3d());
        box.addView(car3d, new FrameLayout.LayoutParams(-1, -1));
        vChips = Ui.text(this, Ui.medium, 15, Ui.TEXT_2);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cl.topMargin = Ui.u(-16);
        box.addView(vChips, cl);
        vTell = new Lamps.Telltales(this);
        FrameLayout.LayoutParams ttl = new FrameLayout.LayoutParams(Ui.u(360), Ui.u(32), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        vTell.centred = true;          // in the middle, just under the line of text, as on a dashboard
        ttl.topMargin = Ui.u(12);
        box.addView(vTell, ttl);
        FrameLayout.LayoutParams eyl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        eyl.rightMargin = Ui.u(14); eyl.bottomMargin = Ui.u(-12);
        box.addView(topButton(car3d, false), eyl);
        row.addView(box, new LinearLayout.LayoutParams(0, -1, 1f));

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setBackground(Ui.card());
        side.setPadding(Ui.u(26), Ui.u(18), Ui.u(20), Ui.u(18));
        LinearLayout top = new LinearLayout(this);
        float big = 72 * Ui.room("108", Ui.light, 72 * Ui.theme.size, 128);
        vSpeed = stat("Vitesse", big);
        top.addView(vSpeed.root, new LinearLayout.LayoutParams(0, -2, 1.4f));
        vGear = stat("Rapport", big);
        top.addView(vGear.root, new LinearLayout.LayoutParams(0, -2, 1f));
        side.addView(top);
        Stat[][] g = new Stat[3][];
        vRpm = stat("Régime", 30); vWater = stat("Eau", 30);
        vBoost = stat("Turbo", 30); vFuel = stat("Conso ≈", 30);
        vBatt = stat("Batterie", 30);
        g[0] = new Stat[] { vRpm, vWater }; g[1] = new Stat[] { vBoost, vFuel }; vTank = stat("Carburant", 30); vTank.root.setOnClickListener(tankTap);
        g[2] = new Stat[] { vBatt, vTank };
        for (Stat[] rr : g) {
            LinearLayout r = new LinearLayout(this);
            for (Stat st : rr) r.addView(st.root, new LinearLayout.LayoutParams(0, -2, 1f));
            if (rr.length == 1) r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = Ui.u(18);
            side.addView(r, rl);
        }
        vTankBar = new Ui.Progress(this);
        LinearLayout.LayoutParams vbl = new LinearLayout.LayoutParams(-1, Ui.u(6));
        vbl.topMargin = Ui.u(18);
        side.addView(vTankBar, vbl);
        vTankNote = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
        LinearLayout.LayoutParams vnl = new LinearLayout.LayoutParams(-1, -2);
        vnl.topMargin = Ui.u(10);
        side.addView(vTankNote, vnl);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Ui.u(400), -1);
        sl.leftMargin = Ui.u(14);
        row.addView(side, sl);
        return row;
    }

    View chartCard(String title, Chart ch, Stat a, Stat b) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card());
        c.setPadding(Ui.u(22), Ui.u(14), Ui.u(18), Ui.u(12));
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.BOTTOM);
        h.addView(Ui.label(this, title, Ui.TEXT_2), new LinearLayout.LayoutParams(0, -2, 1f));
        h.addView(a.root, new LinearLayout.LayoutParams(Ui.u(150), -2));
        h.addView(b.root, new LinearLayout.LayoutParams(Ui.u(150), -2));
        c.addView(h);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, 0, 1f);
        cl.topMargin = Ui.u(6);
        c.addView(ch, cl);
        return c;
    }

    /** Tab 3: live curves (boost, rpm, speed) over the last two minutes. */
    View buildCarCurves() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        chBoost = new Chart(this); chBoost.series = Car.hBoost; chBoost.max = 1.0f; chBoost.fmt = "%.1f";
        chRpm = new Chart(this); chRpm.series = Car.hRpm; chRpm.max = 2000; chRpm.alertFrom = Gauge.RED_FROM;
        chSpeed = new Chart(this); chSpeed.series = Car.hSpeed; chSpeed.max = 50;
        cBoostNow = stat("Maintenant", 26); cBoostMax = stat("Pic", 26);
        cRpmNow = stat("Maintenant", 26); cRpmMax = stat("Pic", 26);
        cWaterNow = stat("Eau", 26); cSpeedMax = stat("Pic", 26);
        col.addView(chartCard("Turbo (bar)", chBoost, cBoostNow, cBoostMax), new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        l2.topMargin = Ui.u(12);
        col.addView(chartCard("Régime (tr/min)", chRpm, cRpmNow, cRpmMax), l2);
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(-1, 0, 1f);
        l3.topMargin = Ui.u(12);
        col.addView(chartCard("Vitesse (km/h)", chSpeed, cWaterNow, cSpeedMax), l3);
        return col;
    }

    /** Tab 4: trip journal, saved automatically when the ignition goes off. */
    View buildCarLog() {
        LinearLayout row = new LinearLayout(this);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        logList = new LinearLayout(this);
        logList.setOrientation(LinearLayout.VERTICAL);
        sv.addView(logList, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout lc = new LinearLayout(this);
        lc.setOrientation(LinearLayout.VERTICAL);
        TextView csv = Ui.text(this, Ui.medium, 16, Ui.TEXT);
        csv.setText("Exporter en CSV");
        csv.setGravity(Gravity.CENTER);
        csv.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        csv.setPadding(0, Ui.u(11), 0, Ui.u(11));
        csv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveJournal(); extras.exportTrips(); }
        });
        lc.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        lc.addView(csv, new LinearLayout.LayoutParams(-1, -2));
        row.addView(lc, new LinearLayout.LayoutParams(Ui.u(330), -1));
        LinearLayout det = new LinearLayout(this);
        det.setOrientation(LinearLayout.VERTICAL);
        det.setBackground(Ui.card());
        det.setPadding(Ui.u(24), Ui.u(16), Ui.u(20), Ui.u(16));
        logTitle = Ui.text(this, Ui.medium, 22, Ui.TEXT);
        det.addView(logTitle);
        TextView sub = Ui.text(this, Ui.medium, 14, Ui.TEXT_2);
        sub.setText("Vitesse au fil du trajet, en km/h");
        LinearLayout.LayoutParams subl = new LinearLayout.LayoutParams(-2, -2);
        subl.topMargin = Ui.u(4);
        det.addView(sub, subl);
        logChart = new Chart(this);
        logChart.live = false; logChart.max = 50;
        LinearLayout.LayoutParams chl = new LinearLayout.LayoutParams(-1, 0, 1f);
        chl.topMargin = Ui.u(10);
        det.addView(logChart, chl);
        LinearLayout st = new LinearLayout(this);
        lKm = stat("Distance", 30); lDur = stat("Durée", 30); lAvg = stat("Moyenne", 30); lMax = stat("Max", 30); lFuel = stat("Conso ≈", 30);
        for (Stat x : new Stat[] { lKm, lDur, lAvg, lMax, lFuel }) st.addView(x.root, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(-1, -2);
        stl.topMargin = Ui.u(12);
        det.addView(st, stl);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -1, 1f);
        dl.leftMargin = Ui.u(14);
        row.addView(det, dl);
        return row;
    }

    // ---- journal storage (prefs "journal": JSON array, newest first, 40 trips max)
    org.json.JSONObject currentTripJson() throws org.json.JSONException {
        org.json.JSONObject o = new org.json.JSONObject();
        o.put("start", Car.tripStart);
        o.put("end", System.currentTimeMillis());
        o.put("km", Car.tripKm);
        o.put("ms", Car.tripDriveMs);
        o.put("max", Car.tripMax);
        o.put("fuel", Car.tripFuelL).put("cal", Car.fuelCal).put("est", Fills.ESTIMATE);
        org.json.JSONArray cv = new org.json.JSONArray();
        for (Float f : Car.tripCurve) cv.put(Math.round(f * 10) / 10.0);
        o.put("curve", cv);
        return o;
    }

    org.json.JSONArray journal() {
        try { return new org.json.JSONArray(prefs.getString("journal", "[]")); }
        catch (Exception e) { return new org.json.JSONArray(); }
    }

    /** Store (or update, same start time) the current trip if it is worth it. */
    void saveJournal() { saveJournal(System.currentTimeMillis()); }

    void saveJournal(long end) {
        if (Car.tripKm < 0.2 || Car.tripStart == 0) return;
        try {
            org.json.JSONArray old = journal(), out = new org.json.JSONArray();
            out.put(currentTripJson().put("end", end));
            for (int i = 0; i < old.length() && out.length() < 40; i++) {
                org.json.JSONObject o = old.getJSONObject(i);
                if (o.optLong("start") != Car.tripStart) out.put(o);
            }
            prefs.edit().putString("journal", out.toString()).apply();
        } catch (Exception ignored) {}
    }

    int logSel;

    void fillCarLog() {
        if (logList == null) return;
        logList.removeAllViews();
        final java.util.List<org.json.JSONObject> rows = new ArrayList<>();
        try {
            if (Car.tripKm >= 0.05) rows.add(currentTripJson().put("live", true));
            org.json.JSONArray j = journal();
            for (int i = 0; i < j.length(); i++) {
                org.json.JSONObject o = j.getJSONObject(i);
                if (Car.tripKm >= 0.05 && o.optLong("start") == Car.tripStart) continue;
                rows.add(o);
            }
        } catch (Exception ignored) {}
        if (rows.isEmpty()) {
            TextView t = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
            t.setSingleLine(false);
            t.setText("Aucun trajet pour l'instant.\nChaque trajet s'enregistre tout seul à la coupure du contact.");
            t.setPadding(Ui.u(8), Ui.u(8), Ui.u(8), Ui.u(8));
            logList.addView(t);
            logTitle.setText("Journal des trajets");
            logChart.series = null; logChart.invalidate();
            for (Stat x : new Stat[] { lKm, lDur, lAvg, lMax, lFuel }) x.set("--", "");
            return;
        }
        if (logSel >= rows.size()) logSel = 0;
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("EEE d MMM, HH:mm", Locale.FRANCE);
        for (int i = 0; i < rows.size(); i++) {
            final int idx = i;
            org.json.JSONObject o = rows.get(i);
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setPadding(Ui.u(20), Ui.u(12), Ui.u(18), Ui.u(12));
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setCornerRadius(Ui.r(18));
            gd.setColor(i == logSel ? Ui.SELECTED : Ui.CARD);
            gd.setStroke(Math.max(1, Ui.u(1)), Ui.CARD_EDGE);
            r.setBackground(Ui.pressable(gd, Ui.u(18)));
            TextView t1 = Ui.text(this, Ui.medium, 17, Ui.TEXT);
            String when = o.optBoolean("live") ? "En cours" : df.format(new java.util.Date(o.optLong("start")));
            t1.setText(when.substring(0, 1).toUpperCase(Locale.FRANCE) + when.substring(1));
            r.addView(t1);
            TextView t2 = Ui.text(this, Ui.regular, 14, Ui.TEXT_2);
            t2.setText(String.format(Locale.FRANCE, "%.1f km  ·  %d min  ·  max %d km/h", o.optDouble("km"), o.optLong("ms") / 60000, o.optInt("max")));
            LinearLayout.LayoutParams t2l = new LinearLayout.LayoutParams(-2, -2);
            t2l.topMargin = Ui.u(4);
            r.addView(t2, t2l);
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { logSel = idx; fillCarLog(); }
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.bottomMargin = Ui.u(10);
            logList.addView(r, rl);
        }
        org.json.JSONObject o = rows.get(logSel);
        String when = o.optBoolean("live") ? "Trajet en cours" : df.format(new java.util.Date(o.optLong("start")));
        logTitle.setText(when.substring(0, 1).toUpperCase(Locale.FRANCE) + when.substring(1));
        org.json.JSONArray cv = o.optJSONArray("curve");
        float[] arr = new float[cv == null ? 0 : cv.length()];
        for (int k = 0; k < arr.length; k++) arr[k] = (float) cv.optDouble(k);
        logChart.series = arr; logChart.invalidate();
        double km = o.optDouble("km"); long ms = o.optLong("ms"); double fuel = o.optDouble("fuel");
        lKm.set(String.format(Locale.FRANCE, "%.1f", km), "km");
        long min = ms / 60000;
        if (min >= 60) lDur.set((min / 60) + ":" + String.format(Locale.FRANCE, "%02d", min % 60), "h"); else lDur.set(String.valueOf(min), "min");
        lAvg.set(ms > 60000 ? String.valueOf(Math.round(km / (ms / 3_600_000.0))) : "--", "km/h");
        lMax.set(String.valueOf(o.optInt("max")), "km/h");
        lFuel.set(km >= 1 && fuel > 0 ? String.format(Locale.FRANCE, "%.1f", fuel * 100 / km) : "--", "L/100");
    }

    /** Values of the 3D view and the curves tab. */
    /** Fuel level now, or the last one known (kept when the ESP32 is silent), -1 = never seen. */
    int tankPct() {
        if (tankLive()) {
            if (!Bench.active && Esp.fuel != prefs.getInt("tankPct", -1)) prefs.edit().putInt("tankPct", Esp.fuel).apply();
            return Esp.fuel;
        }
        return prefs.getInt("tankPct", -1);
    }

    static boolean tankLive() { return Esp.fuel >= 0 && Esp.fuelAt > 0 && android.os.SystemClock.elapsedRealtime() - Esp.fuelAt < 60_000; }

    private float usualL100 = -1;
    private long usualAt;

    /** Consumption of this trip and the last ten of the journal together; read again once a minute. */
    float usualL100() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (usualAt != 0 && now - usualAt < 60_000) return usualL100;
        usualAt = now;
        double l = Car.tripFuelL, km = l > 0 ? Car.tripKm : 0;
        org.json.JSONArray j = journal();
        for (int i = 0, n = 0; i < j.length() && n < 10; i++) {
            org.json.JSONObject o = j.optJSONObject(i);
            if (o == null || o.optLong("start") == Car.tripStart || o.optDouble("fuel", 0) <= 0) continue;      // the current trip may already be in it
            km += o.optDouble("km", 0);
            l += o.optDouble("fuel", 0);
            n++;
        }
        return usualL100 = Tank.average(km, l);
    }

    /** Fuel shown in litres rather than in percent: Réglages > Voiture, or a tap on the level. */
    boolean tankLitres() { return prefs.getBoolean("tankLitres", false); }

    void setTankLitres(boolean litres) {
        prefs.edit().putBoolean("tankLitres", litres).apply();
        if (stTank != null) renderTank(stTank, tankBar, tankNote);
        if (vTank != null) renderTank(vTank, vTankBar, vTankNote);
        renderCarTileValues();
    }

    private final View.OnClickListener tankTap = new View.OnClickListener() {
        @Override public void onClick(View v) { setTankLitres(!tankLitres()); }
    };

    void renderTank(Stat st, Ui.Progress bar, TextView note) {
        int pct = tankPct();
        boolean live = tankLive(), low = pct >= 0 && pct <= Tank.LOW;
        boolean litres = tankLitres();
        st.set(Tank.value(pct, litres), litres ? "L" : "%", low ? Ui.ACCENT : live || pct < 0 ? Ui.TEXT : Ui.TEXT_2);
        bar.set(Math.max(0, pct) / 100f);
        if (pct < 0) { note.setText("En attente de l'ESP32"); return; }
        int own = Car.range(), km = own > 0 ? own : Tank.range(pct, usualL100());
        note.setText((litres ? pct + " %" : "≈ " + Tank.value(pct, true) + " L") + (km >= 0 ? "   ·   ≈ " + km + " km" : "") + (live ? "" : "   ·   dernier relevé"));
    }

    void renderCarTabs(long now, String spd, String gear, int rpmNow, boolean obdFresh) {
        if (car3d != null) { car3d.setLamps(Lamps.state); car3d.setOpen(Car.open); }
        if (carTile3d != null) { carTile3d.setLamps(Lamps.state); carTile3d.setOpen(Car.open); }
        if (carTab == 0 && vSpeed != null) {
            vSpeed.set(spd, "km/h");
            vGear.set(gear, "");
            vRpm.set(rpmNow >= 0 ? String.valueOf(rpmNow) : "--", "tr/min");
            vWater.set(Car.water() > -40 ? String.valueOf(Car.water()) : "--", "°C");
            float boost = Obd.boostBar();
            vBoost.set(obdFresh && !Float.isNaN(boost) ? String.format(Locale.FRANCE, "%.2f", Math.max(0f, boost)) : "--", "bar");
            if (Car.fuelKnown()) {
                float l100 = Car.fuelL100();
                if (Car.speed >= 5 && l100 >= 0) vFuel.set(String.format(Locale.FRANCE, "%.1f", Math.min(99.9f, l100)), "L/100");
                else vFuel.set(String.format(Locale.FRANCE, "%.1f", Car.fuelLh), "L/h");
            } else vFuel.set("--", "");
            float batteryV = battery();
            vBatt.set(batteryV > 0 ? String.format(Locale.FRANCE, "%.1f", batteryV) : "--", "V", batteryV > 0 && batteryV < 11.9f ? Ui.ACCENT : Ui.TEXT);
            renderTank(vTank, vTankBar, vTankNote);
            String wrong = Bench.active ? "" : Extras.watched.line();
            String chips = Car.anyOpen() ? Car.openSummary() : wrong.isEmpty() ? "Tout est fermé" : wrong;
            if (Bench.active) chips = "ESSAI   ·   " + chips;
            vChips.setText(chips);
            vChips.setTextColor(Car.anyOpen() || !wrong.isEmpty() ? Ui.ACCENT : Ui.TEXT_2);
        }
        if (carTab == 2 && cBoostNow != null) {
            float[] b = Chart.stats(Car.hBoost, chBoost.windowMs), r = Chart.stats(Car.hRpm, chRpm.windowMs), s = Chart.stats(Car.hSpeed, chSpeed.windowMs);
            cBoostNow.set(Float.isNaN(b[2]) ? "--" : String.format(Locale.FRANCE, "%.2f", b[2]), "bar");
            cBoostMax.set(Float.isNaN(b[1]) ? "--" : String.format(Locale.FRANCE, "%.2f", b[1]), "bar");
            cRpmNow.set(Float.isNaN(r[2]) ? "--" : String.valueOf(Math.round(r[2])), "");
            cRpmMax.set(Float.isNaN(r[1]) ? "--" : String.valueOf(Math.round(r[1])), "", !Float.isNaN(r[1]) && r[1] >= Gauge.RED_FROM ? Ui.ACCENT : Ui.TEXT);
            cWaterNow.set(Float.isNaN(s[2]) ? "--" : String.valueOf(Math.round(s[2])), "km/h");
            cWaterNow.label.setText("Maintenant");
            cSpeedMax.set(Float.isNaN(s[1]) ? "--" : String.valueOf(Math.round(s[1])), "km/h");
        }
    }

    // ------------------------------------------------------------------ screen brightness

    private float brightness = -1f;

    /** Dimmed while the car's sensor sees dark, if asked for. -1 leaves the unit's own setting. */
    float baseBrightness() {
        float own = Backlight.own(this);
        if (!prefs.getBoolean("sensorDim", false) || !Esp.lightKnown() || !Esp.dim()) return own;
        float dim = prefs.getInt("sensorLevel", 35) / 100f;
        return own < 0 ? dim : Math.min(own, dim);
    }

    void sensorTick() {
        float want = baseBrightness();
        if (want == brightness || night.showing()) return;
        brightness = want;
        android.view.WindowManager.LayoutParams p = getWindow().getAttributes();
        p.screenBrightness = want;
        getWindow().setAttributes(p);
    }

    // ------------------------------------------------------------------ surroundings of the 3D car

    /** Speed, weather and sun for the 3D views; cheap, called on every car update and once a second. */
    void updateScene() {
        long now = System.currentTimeMillis();
        float sp = Bench.active ? Bench.speed : now - Car.speedAt() < CAR_STALE && Car.speed > 0 ? Car.speed : 0;
        Scene sc;
        if (Bench.active && Bench.scene > 0) sc = Bench.scene == 1 ? Scene.studio() : Scene.simulated(Bench.scene - 1);
        else if (!prefs.getBoolean("sceneReal", true)) sc = Scene.studio();
        else {
            double t = Esp.linked() && !Float.isNaN(Esp.ext) ? Esp.ext : lastWeather != null ? lastWeather.temp : Double.NaN;
            long[] sun = sunToday();
            long rise = sun == null ? now - 6 * 3600_000L : sun[0], set = sun == null ? now + 6 * 3600_000L : sun[1];
            if (Esp.lightKnown() && Esp.dim()) set = now - 2 * 3600_000L;      // tunnel, dusk: the car says it is dark
            int code = lastWeather == null ? -1 : lastWeather.code, drops = Esp.rain();
            // rain on the windscreen says more than the weather forecast
            if (drops > 0) code = drops == 1 ? 61 : drops == 2 ? 63 : 65;
            sc = Scene.of(code, t, now, rise, set);
        }
        // the frost leaves the windows with the heat of the cabin; without that value, the coolant tells what the heater can give
        float cool = Bench.active ? 30f + 45f * Bench.cabin / 20f : Car.water() > -40 ? Car.water() : Float.NaN;
        boolean melted = Glass.heat(now, Esp.heater(), Esp.cabin(), cool, sc.frost > 0.01f || sc.snow > 0.01f, Bench.active ? 20f : 1f);
        if (melted && !Bench.active && now - glassSaved > 30_000) { glassSaved = now; prefs.edit().putString("glass", Glass.save(now)).apply(); }
        float every = Esp.wipersKnown() ? 0f : Glass.every(Math.max(sc.rain, sc.flakes));
        float st = Esp.steer();
        boolean ch = sp != Scene.speed || melted || every != Scene.wipe || st != Scene.steer || Esp.wipersKnown() && Glass.step(SystemClock.uptimeMillis(), 0f) || Esp.rearKnown() && Glass.stepRear(SystemClock.uptimeMillis()) || !sc.same(Scene.now);
        Scene.wipe = every;
        Scene.steer = st;
        Scene.speed = sp;
        if (!ch) return;
        Scene.now = sc;
        if (car3d != null) car3d.sceneChanged();
        if (carTile3d != null) carTile3d.sceneChanged();
    }

    long glassSaved;

    static boolean greeted;            // once per start of the launcher, then at each ignition
    static long helloWanted;
    /** when it was last played (elapsed ms), 0 = not yet */
    static long helloPlayed;

    /** At the start of the unit several things ask for the greeting, seconds apart: one is enough. */
    static boolean playedLately(long played, long now) { return played != 0 && now - played < 90_000; }

    /** Plays the greeting on the 3D view being shown, now or as soon as Noir is back on screen. */
    void hello(boolean force) {
        if (!force && !prefs.getBoolean("hello3d", true)) return;
        if (!force && playedLately(helloPlayed, SystemClock.elapsedRealtime())) { helloWanted = 0; return; }
        boolean panel = carPanel != null && carPanel.getVisibility() == View.VISIBLE && carTab == 0;
        Car3DView v = panel ? car3d : carTile3d;
        if (!resumed || v == null) { helloWanted = SystemClock.elapsedRealtime(); return; }
        helloWanted = 0;
        helloPlayed = SystemClock.elapsedRealtime();
        v.hello();
    }

    boolean resumed;

    // ---- test bench: everything the ESP32 and the car would say, by hand
    View benchLayer;
    LinearLayout benchBody;
    TextView benchInfo;

    void showBench(boolean show) {
        // panel closed, nothing playing: one minute to look at the car, then back to the real one
        if (!show && Bench.active && Bench.demo < 0) Bench.until = Math.min(Bench.until, SystemClock.uptimeMillis() + 60_000);
        FrameLayout root = (FrameLayout) findViewById(android.R.id.content);
        if (benchLayer != null) { root.removeView(benchLayer); benchLayer = null; benchBody = null; benchInfo = null; }
        if (!show) return;
        Bench.start();
        showSettings(false);
        showDrawer(false);
        showCar(true);
        selectCarTab(0);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Ui.BG);
        col.setClickable(true);
        col.setPadding(Ui.u(20), Ui.u(16), Ui.u(20), 0);
        TextView title = Ui.text(this, Ui.light, 28, Ui.TEXT);
        title.setText("Banc d'essai");
        col.addView(title);
        benchInfo = Ui.text(this, Ui.regular, 14, Ui.TEXT_2);
        benchInfo.setSingleLine(false);
        col.addView(benchInfo);
        final ScrollView sv = new ScrollView(this);
        benchBody = new LinearLayout(this);
        benchBody.setOrientation(LinearLayout.VERTICAL);
        benchBody.setPadding(0, 0, 0, Ui.u(20));
        sv.addView(benchBody);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        benchLayer = col;
        root.addView(col, new FrameLayout.LayoutParams(Ui.u(440), -1, Gravity.END));
        fillBench();
        ui.removeCallbacks(benchTick);
        ui.post(benchTick);
    }

    /** A titled block of pills, three to a line. */
    void benchPills(String title, String[] names, boolean[] on, final Choice cb) {
        TextView t = Ui.label(this, title, Ui.TEXT_2);
        t.setPadding(0, Ui.u(16), 0, Ui.u(2));
        benchBody.addView(t);
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.topMargin = Ui.u(8);
                benchBody.addView(row, rl);
            }
            final int which = i;
            TextView p = Ui.text(this, Ui.medium, 14, on != null && on[i] ? Ui.ON_ACCENT : Ui.TEXT);
            p.setText(names[i]);
            p.setGravity(Gravity.CENTER);
            p.setPadding(Ui.u(4), Ui.u(13), Ui.u(4), Ui.u(13));
            p.setBackground(on != null && on[i] ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
            p.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!Bench.active) Bench.start();
                    Bench.until = SystemClock.uptimeMillis() + Bench.MAX_MS;
                    cb.choose(which);
                    benchNow();
                    if (benchBody != null) fillBench();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % 3 > 0) lp.leftMargin = Ui.u(8);
            row.addView(p, lp);
        }
        for (int i = names.length; i % 3 != 0; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.leftMargin = Ui.u(8);
            row.addView(new View(this), lp);
        }
    }

    static boolean[] only(int n, int k) { boolean[] b = new boolean[n]; if (k >= 0 && k < n) b[k] = true; return b; }

    void fillBench() {
        benchBody.removeAllViews();
        benchPills("Démarrer", new String[] { "Tout tester", "Accueil", "Fermer" }, new boolean[] { Bench.demo >= 0, false, false }, new Choice() {
            @Override public void choose(int w) {
                if (w == 0) Bench.startDemo();
                else if (w == 1) { Bench.demo = -1; hello(true); }
                else showBench(false);
            } });
        if (Record.supported()) {
            final boolean busy = Record.state != Record.IDLE;
            benchPills("Filmer l'écran pendant le test", busy ? new String[] { "Arrêter la vidéo" }
                    : Record.video != null ? new String[] { "Tester et filmer", "Voir", "Partager" } : new String[] { "Tester et filmer" }, new boolean[] { busy, false, false }, new Choice() {
                @Override public void choose(int w) {
                    if (busy) { Record.end(); return; }
                    if (w > 0) { openVideo(w == 2); return; }
                    try { startActivityForResult(Record.consent(MainActivity.this), REQ_RECORD); }
                    catch (Exception e) { toast("Ce poste ne propose pas l'enregistrement de l'écran"); }
                } });
        }
        boolean[] l = new boolean[Bench.LAMP_BITS.length];
        for (int k = 0; k < l.length; k++) l[k] = (Bench.lamps & Bench.LAMP_BITS[k]) != 0;
        benchPills("Feux", Bench.LAMP_NAMES, l, new Choice() { @Override public void choose(int w) { Bench.toggleLamp(w); } });
        benchPills("Ouvrants", Bench.DOOR_NAMES, Car.open.clone(), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Car.open[w] = !Car.open[w]; } });
        String[] sp = new String[Bench.SPEEDS.length];
        int si = -1;
        for (int k = 0; k < sp.length; k++) { sp[k] = Bench.SPEEDS[k] == 0 ? "Arrêt" : Bench.SPEEDS[k] + " km/h"; if (Bench.SPEEDS[k] == Bench.speed) si = k; }
        benchPills("Vitesse (roues et route)", sp, only(sp.length, si), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.speed = Bench.SPEEDS[w]; } });
        int vi = -1;
        for (int k = 0; k < Bench.STEER.length; k++) if (Bench.STEER[k] == Bench.steer) vi = k;
        benchPills("Volant", Bench.STEER_NAMES, only(Bench.STEER.length, vi), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.steer = Bench.STEER[w]; } });
        benchPills("Radars de stationnement", Bench.RADAR, only(Bench.RADAR.length, Bench.radar), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.setRadar(w); if (w > 0 && Bench.speed > 10) Bench.speed = 0; } });
        benchPills("Capteur de lumière (thème « Capteur » pour voir l'effet, après 3 s)", Bench.LIGHT, only(Bench.LIGHT.length, Bench.light), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.light = w; } });
        benchPills("Capteur de pluie", Bench.DROPS, only(Bench.DROPS.length, Bench.drops), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.drops = w; } });
        benchPills("Temps et lumière", Bench.SCENES, only(Bench.SCENES.length, Bench.scene), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.setScene(w); } });
        benchPills("Essuie-glaces (avec la pluie ou la neige)", Bench.WIPERS, only(Bench.WIPERS.length, Bench.wiper), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.setWiper(w); } });
        benchPills("Essuie-glace arrière (avec la pluie ou la neige)", Bench.REAR, only(Bench.REAR.length, Bench.rear), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.rear = w; } });
        String[] ca = new String[Bench.CABIN.length];
        int ci = -1;
        for (int k = 0; k < ca.length; k++) { ca[k] = Bench.CABIN[k] + " °C"; if (Bench.CABIN[k] == Bench.cabin) ci = k; }
        benchPills("Habitacle (le givre fond, 20 fois plus vite ici)", ca, only(ca.length, ci), new Choice() {
            @Override public void choose(int w) { Bench.demo = -1; Bench.cabin = Bench.CABIN[w]; } });
        String[] ex = new String[Bench.EXT.length];
        int ei = -1;
        for (int k = 0; k < ex.length; k++) { ex[k] = String.format(Locale.FRANCE, "%.1f °C", Bench.EXT[k]); if (Bench.EXT[k] == Bench.ext) ei = k; }
        benchPills("Température extérieure", ex, only(ex.length, ei), new Choice() { @Override public void choose(int w) { Bench.ext = Bench.EXT[w]; } });
        String[] fu = new String[Bench.FUEL.length];
        int fi = -1;
        for (int k = 0; k < fu.length; k++) { fu[k] = Bench.FUEL[k] + " %"; if (Bench.FUEL[k] == Bench.fuel) fi = k; }
        benchPills("Carburant", fu, only(fu.length, fi), new Choice() { @Override public void choose(int w) { Bench.fuel = Bench.FUEL[w]; } });
        benchPills("Terminer", new String[] { "Tout arrêter" }, null, new Choice() {
            @Override public void choose(int w) { Bench.stop(); showBench(false); } });
        benchText();
    }

    void openVideo(boolean share) {
        Intent i = share ? new Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, Record.video)
                : new Intent(Intent.ACTION_VIEW).setDataAndType(Record.video, "video/mp4");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(share ? Intent.createChooser(i, "Partager la vidéo") : i); }
        catch (Exception e) { toast("Aucune appli pour ouvrir la vidéo"); }
    }

    /** One line about the recording, empty when there is nothing to say. */
    static String recordText() {
        if (Record.state != Record.IDLE) return "\nVidéo : enregistrement en cours";
        if (!Record.error.isEmpty()) return "\nVidéo : échec, " + Record.error;
        return Record.video == null ? "" : "\nVidéo : Movies/Noir/" + Record.name + " (" + Math.max(1, Record.bytes / 1_000_000) + " Mo)";
    }

    void benchText() {
        if (benchInfo == null) return;
        String d = Bench.demoText();
        long left = Math.max(0, Bench.until - SystemClock.uptimeMillis()) / 60_000 + 1;
        boolean run = SystemClock.uptimeMillis() - Car3DView.fpsAt < 1500;
        String err = Car3DView.lastError;
        benchInfo.setText((d != null ? "Démo " + d : "Reste actif " + left + " min après fermeture, compteurs de trajet non touchés")
                + "\nFluidité 3D : " + (run ? Math.round(Car3DView.fps) + " images/s" + (Car3DView.renderPct < 100 ? " (rendu à " + Car3DView.renderPct + " %)" : "") : "au repos")
                + (Dash.live() && Dash.lookMs > 0 ? "\nDashcam : analyse en " + Dash.lookMs + " ms" : "")
                + (Living.on() && Living.cost > 0 ? "\nFond : " + Math.round(Living.cost) + " ms par image" + (Living.steps() > 0 ? ", allégé " + Living.steps() + " fois" : "") : "") + "   ·   Nyx " + VERSION
                + (err.isEmpty() ? "" : "\nErreur 3D : " + err)
                + recordText()
                + "\nDernier message : " + Esp.lastLine);
    }

    /** What the user calls the car; empty: nothing is written. */
    String carName() { return prefs.getString("carName", "Ma voiture"); }

    private void nameCar(String name) {
        if (name == null) prefs.edit().remove("carName").apply();
        else prefs.edit().putString("carName", name.length() > 28 ? name.substring(0, 28).trim() : name).apply();
        fillSettings();
        applyBars();
        renderTiles();
    }

    private void editCarName() {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setSingleLine(true);
        e.setText(carName());
        e.setSelectAllOnFocus(true);
        track(new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Nom de la voiture")
                .setMessage("Vide : aucun nom")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { nameCar(e.getText().toString().trim()); }
                }).show());
    }

    int benchSeen = -2, recordSeen = -1;

    /** Applies the bench state at once. */
    void benchNow() {
        Bench.tick();
        if (Bench.hello) { Bench.hello = false; hello(true); }
        renderCar(true);
    }

    boolean rearSeen;      // the demo has turned the car round to show its rear wiper

    final Runnable benchTick = new Runnable() {
        @Override public void run() {
            ui.removeCallbacks(this);
            if (isDestroyed()) return;
            boolean on = Bench.active;
            if (on) benchNow();
            if ((benchSeen != Bench.demo || recordSeen != Record.state) && benchBody != null) { benchSeen = Bench.demo; recordSeen = Record.state; fillBench(); }
            if (car3d != null && rearSeen != Bench.showsRear()) { rearSeen = Bench.showsRear(); car3d.look(rearSeen ? 6 : 0); }
            benchText();
            if (Bench.active) ui.postDelayed(this, 250);
            else if (on) { renderCar(true); if (benchBody != null) fillBench(); }
        }
    };

    void showCar(boolean show) {
        if (carPanel == null || (carPanel.getVisibility() == View.VISIBLE) == show) return;
        if (show) {
            if (!carSharing) carSharing = Car.enableSharing(this);
            Obd.kick();
            if (carTile3d != null) carTile3d.setVisibility(View.INVISIBLE);   // two GL surfaces must not overlap
            readBattery();
            carPanel.setAlpha(0f);
            carPanel.setTranslationY(Ui.u(30));
            carPanel.setTag(null);
            carPanel.setVisibility(View.VISIBLE);
            renderCar(true);
            updateDoorPopup();
            carPanel.animate().alpha(1f).translationY(0).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            carPanel.setTag(Boolean.FALSE);
            updateDoorPopup();
            carPanel.animate().alpha(0f).translationY(Ui.u(30)).setDuration(140).withEndAction(new Runnable() {
                @Override public void run() { carPanel.setVisibility(View.GONE); newCarTile(); }
            }).start();
        }
    }

    /** Nothing of this view reaches the screen: it is hidden, or a whole page is over it. */
    static boolean unseen(View v) {
        if (!v.isShown() || v.getWindowVisibility() != View.VISIBLE) return true;
        for (View q = v; q != null; q = q.getParent() instanceof View ? (View) q.getParent() : null)
            if (q.getClipBounds() != null && q.getClipBounds().isEmpty()) return true;
        return false;
    }

    private static final android.graphics.Rect NOTHING = new android.graphics.Rect();

    /**
     * What a whole page hides isn't drawn at all: on the head unit, texts and buttons of the home screen came through the
     * pages opened over it. Asked before each picture, so that every page is concerned, whoever opens it.
     */
    boolean underPages(ViewGroup g, boolean hidden) {
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View v = g.getChildAt(i);
            v.setClipBounds(hidden ? NOTHING : null);
            if (hidden) continue;
            if (v == rootView) hidden = underPages((ViewGroup) v, false);
            else hidden = v.getVisibility() == View.VISIBLE && v.isOpaque() && v.getAnimation() == null && v.getTranslationX() == 0 && v.getTranslationY() == 0 && v.getScaleX() == 1 && v.getScaleY() == 1
                    && v.getLeft() <= 0 && v.getTop() <= 0 && v.getRight() >= g.getWidth() && v.getBottom() >= g.getHeight();
        }
        return hidden;
    }
    private View rootView;

    private int covers;

    /**
     * A list over the whole screen: the home under it is taken off meanwhile. With the 3D view still drawing below,
     * the head unit's screen lost the list's text now and then.
     */
    void cover(View layer) {
        layer.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                covers++;
                if (grid != null) grid.setVisibility(View.INVISIBLE);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                covers--;
                ui.post(new Runnable() { @Override public void run() {
                    if (covers > 0 || grid == null || grid.getVisibility() == View.VISIBLE) return;
                    grid.setVisibility(View.VISIBLE);
                    newCarTile();
                } });
            }
        });
    }

    /**
     * After the car page, the home's 3D view is made anew, as at start: shown again, the old surface could come back
     * shifted down and cut off on the head unit. The angle it was left at is kept.
     */
    private void newCarTile() {
        Car3DView old = carTile3d;
        if (old == null || carPanel.getVisibility() == View.VISIBLE && carPanel.getTag() != Boolean.FALSE) return;
        if (!old.fragile()) { old.setVisibility(View.VISIBLE); return; }
        float yaw = old.yaw, pitch = old.pitch, zoom = old.zoom;
        renderTiles();
        if (carTile3d != null) { carTile3d.yaw = yaw; carTile3d.pitch = pitch; carTile3d.zoom = zoom; }
    }

    /** Engine fault codes: read, explain, clear. */
    void showDtc() { diag.show(); }

    /** Full-screen list of everything heard from the vendor apps, plus the sys.qf properties. */
    void showCarDebug() {
        final FrameLayout root = (FrameLayout) findViewById(android.R.id.content);
        final FrameLayout layer = new FrameLayout(this);
        layer.setBackgroundColor(Ui.BG);
        layer.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(32), Ui.u(18), Ui.u(32), Ui.u(12));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, Ui.light, 32, Ui.TEXT);
        title.setText("Données brutes du poste");
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView body = Ui.text(this, Ui.regular, 15, Ui.TEXT);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        body.setSingleLine(false);
        body.setTextIsSelectable(true);
        TextView simB = Ui.text(this, Ui.medium, 18, Ui.TEXT_2);
        simB.setText("Banc d'essai");
        simB.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        simB.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
        simB.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { root.removeView(layer); showBench(true); }
        });
        head.addView(simB);
        String[] btns = { "Scan OBD complet", "Actualiser", "Fermer" };
        for (int i = 0; i < 3; i++) {
            final int which = i - 1;
            if (i == 0) {
                TextView b = Ui.text(this, Ui.medium, 18, Ui.TEXT_2);
                b.setText(btns[0]);
                b.setBackground(Ui.pill(0, Ui.PILL_EDGE));
                b.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!Obd.status.equals("connecté")) { toast("OBD non connecté : " + Obd.status); return; }
                        toast("Scan lancé (1 à 2 min), contact mis");
                        Obd.fullScan(new Runnable() { @Override public void run() { fillCarDebug(body); } });
                        fillCarDebug(body);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.leftMargin = Ui.u(12);
                head.addView(b, lp);
                continue;
            }
            TextView b = Ui.text(this, Ui.medium, 18, i == 2 ? Ui.TEXT : Ui.TEXT_2);
            b.setText(btns[i]);
            b.setBackground(Ui.pill(0, Ui.PILL_EDGE));
            b.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (which == 0) fillCarDebug(body); else root.removeView(layer);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = Ui.u(12);
            head.addView(b, lp);
        }
        col.addView(head);
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1f);
        sl.topMargin = Ui.u(12);
        col.addView(sv, sl);
        layer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        fillCarDebug(body);
    }

    void fillCarDebug(final TextView out) {
        final StringBuilder sb = new StringBuilder();
        long now = System.currentTimeMillis();
        sb.append("ESP32 (127.0.0.1:3160) : ").append(Esp.status).append(Esp.lastLine.isEmpty() ? "" : "   " + Esp.lastLine).append('\n');
        sb.append("PARTAGE CAN : ").append(carSharing ? "actif" : "pas d'accès (pm grant ... WRITE_SECURE_SETTINGS)").append('\n');
        sb.append("\nVALEURS DÉCODÉES\n");
        sb.append("  vitesse ").append(Car.speed).append(" (").append(Car.speedSource).append(Car.canFresh() ? ", CAN reçu" : ", pas de CAN").append(")   régime ").append(Car.rpm)
                .append("   (reçus ").append(ago(Car.lastBody)).append(")\n");
        sb.append("  portes AVG ").append(Car.open[0] ? 1 : 0).append(" AVD ").append(Car.open[1] ? 1 : 0)
                .append(" ARG ").append(Car.open[2] ? 1 : 0).append(" ARD ").append(Car.open[3] ? 1 : 0)
                .append(" hayon ").append(Car.open[4] ? 1 : 0).append(" capot ").append(Car.open[5] ? 1 : 0)
                .append("   (reçues ").append(ago(Car.lastDoors)).append(")\n");
        sb.append("  feux : croisement ").append(Car.lowBeam ? 1 : 0).append(" route ").append(Car.highBeam ? 1 : 0)
                .append(" AB-AV ").append(Car.fogFront ? 1 : 0).append(" AB-AR ").append(Car.fogRear ? 1 : 0)
                .append(" cligno G ").append(Car.turnL ? 1 : 0).append(" D ").append(Car.turnR ? 1 : 0)
                .append(" warnings ").append(Car.hazard ? 1 : 0).append("   phares (poste) ").append(headlightOn ? 1 : 0).append('\n');
        sb.append("  frein à main ").append(Car.handbrake ? 1 : 0).append("   ceinture ").append(Car.belt ? 1 : 0)
                .append("   volant ").append(Car.hasAngle ? String.valueOf(Car.angle) : "--")
                .append("   carburant ").append(Car.fuel).append("   compteur ").append(Car.odometer).append('\n');
        sb.append("  OBD : ").append(Obd.status).append(Obd.deviceName.isEmpty() ? "" : "  [" + Obd.deviceName + "]")
                .append(Obd.protocol.isEmpty() ? "" : "  protocole " + Obd.protocol).append('\n');
        sb.append("        eau ").append(Obd.coolant > -40 ? Obd.coolant + " °C" : "--").append("   essence ")
                .append(Obd.fuelPct >= 0 ? Obd.fuelPct + " %" : "--").append("   tension ").append(Obd.volts > 0 ? Obd.volts + " V" : "--")
                .append("   dernière réponse : ").append(Obd.lastRaw).append('\n')
                .append("        init : ").append(Obd.initLog).append('\n')
                .append("        PID acceptés : ").append(Obd.supportedList).append('\n')
                .append("        charge ").append(Obd.load).append("  MAP ").append(Obd.mapKpa).append(" kPa  baro ").append(Obd.baroKpa)
                .append("  admission ").append(Obd.intake > -40 ? String.valueOf(Obd.intake) : "--").append("  air ").append(Obd.maf)
                .append(" g/s  pédale ").append(Obd.pedal).append("  papillon ").append(Obd.throttle).append("  temps moteur ").append(Obd.runtime).append(" s  rampe ").append(Obd.railBar).append(" bar\n")
                .append("        rapport ").append(Car.gear).append("  K ").append(String.format(Locale.US, "%.2f", Car.gearK))
                .append("  conso ").append(Car.fuelLh).append(" L/h  trajet ").append(String.format(Locale.US, "%.2f", Car.tripFuelL)).append(" L  calib ").append(Car.fuelCal).append('\n');
        sb.append("  vitesse GPS : ").append(gpsListener == null ? "indisponible" : (Car.lastGps == 0 ? "en attente du fix" : Car.speed + " km/h, " + ago(Car.lastGps))).append('\n');
        sb.append("  batterie ").append(batteryV).append(" V\n");
        sb.append("  trajet : ").append(tripText()).append('\n');
        sb.append("  volume vitesse : +").append(Math.max(0, speedVolLevel)).append('\n');
        if (!Obd.scanReport.isEmpty()) sb.append("\nSCAN OBD").append(Obd.scanning ? " (en cours…)" : "").append('\n').append(Obd.scanReport);
        sb.append("\nMESSAGES REÇUS (nombre)\n");
        if (Car.counts.isEmpty()) sb.append("  aucun pour l'instant\n");
        for (java.util.Map.Entry<String, Integer> e : Car.counts.entrySet())
            sb.append("  ").append(e.getValue()).append("  ").append(e.getKey()).append('\n');
        sb.append("\nPROPRIÉTÉS QUI ONT CHANGÉ (passe en marche arrière puis reviens ici)\n");
        synchronized (Car.changes) { for (String l : Car.changes) sb.append("  ").append(l).append('\n'); }
        if (Car.changes.isEmpty()) sb.append("  aucune pour l'instant\n");
        sb.append("\nDERNIERS MESSAGES\n");
        for (String l : Car.log) sb.append("  ").append(l).append('\n');
        out.setText(sb + "\nPROPRIÉTÉS sys.qf / persist.sys (chargement…)");
        new Thread(new Runnable() {
            @Override public void run() {
                final StringBuilder pr = new StringBuilder("\nPROPRIÉTÉS sys.qf / persist.sys\n");
                try {
                    Process pp = Runtime.getRuntime().exec("getprop");
                    java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(pp.getInputStream()));
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.contains("qf") || line.contains("main_volume") || line.contains("vehicle")
                                || line.contains("can") || line.contains("backcar") || line.contains("acc"))
                            pr.append("  ").append(line).append('\n');
                    }
                    r.close();
                } catch (Exception e) { pr.append("  getprop impossible : ").append(e).append('\n'); }
                // also saved to a file, to pull it with adb (the page is long)
                try {
                    java.io.File f = new java.io.File(getExternalFilesDir(null), "noir-can.txt");
                    java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                    fo.write((sb.toString() + pr).getBytes("UTF-8"));
                    fo.close();
                } catch (Exception ignored) {}
                ui.post(new Runnable() { @Override public void run() { out.setText(sb.toString() + pr); } });
            }
        }).start();
    }

    static final String BT_CONNECT = "android.permission.BLUETOOTH_CONNECT";

    void startObd() {
        if (!prefs.getBoolean("obd", true)) return;
        if (android.os.Build.VERSION.SDK_INT >= 31 && checkSelfPermission(BT_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Obd.status = "permission Bluetooth à accorder";
            return;
        }
        Obd.prefs = prefs;
        diag.watch();
        Obd.start(prefs.getString("obdAddr", null), null);
    }

    android.location.LocationListener gpsListener;

    /** 1 Hz GPS speed: feeds the trip computer and the speed volume when the CAN box sends no speed. */
    void startGpsSpeed() {
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            if (lm == null || !lm.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return;
            gpsListener = new android.location.LocationListener() {
                @Override public void onLocationChanged(android.location.Location l) {
                    Compass.fix(l);
                    if (l.hasSpeed()) {
                        int kmh = Math.round(l.getSpeed() * 3.6f);
                        Car.gpsSpeed(kmh < 3 ? 0 : kmh);   // GPS jitters a few km/h when parked
                    }
                }
                @Override public void onStatusChanged(String p, int st, Bundle b) {}
                @Override public void onProviderEnabled(String p) {}
                @Override public void onProviderDisabled(String p) {}
            };
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, gpsListener, Looper.getMainLooper());
        } catch (Exception e) { gpsListener = null; }
    }

    float batteryV = -1;
    /** measured by the car near the battery, else at the unit's own plug */
    float battery() { return Car.volts() > 0 && Car.canFresh() ? Car.volts() : batteryV; }
    long batteryAt;

    void readBattery() {
        batteryAt = System.currentTimeMillis();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Process pp = Runtime.getRuntime().exec(new String[] { "getprop", "sys.qf.update_battery_power" });
                    java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(pp.getInputStream()));
                    String v = r.readLine();
                    r.close();
                    final float f = v == null || v.trim().isEmpty() ? -1 : Integer.parseInt(v.trim()) / 10f;
                    ui.post(new Runnable() { @Override public void run() { batteryV = f; } });
                } catch (Exception ignored) {}
            }
        }).start();
    }

    static String tripText() {
        long min = Car.tripDriveMs / 60_000;
        String dur = min >= 60 ? (min / 60) + " h " + String.format(Locale.FRANCE, "%02d", min % 60) : min + " min";
        String km = Car.tripKm < 100 ? String.format(Locale.FRANCE, "%.1f", Car.tripKm) : String.valueOf(Math.round(Car.tripKm));
        int avg = Car.avgSpeed();
        float l100 = Car.tripL100();
        return km + " km   ·   " + dur + " de route   ·   moy. " + (avg > 0 ? avg : "--") + " km/h   ·   max " + Car.tripMax + " km/h"
                + (l100 > 0 ? String.format(Locale.FRANCE, "   ·   ≈ %.1f L/100", l100) : "");
    }

    static String ago(long t) {
        if (t == 0) return "jamais";
        long s = (System.currentTimeMillis() - t) / 1000;
        return s < 2 ? "à l'instant" : s < 120 ? "il y a " + s + " s" : "il y a " + (s / 60) + " min";
    }

    /** Values older than this are shown as "--" (engine off, box asleep). */
    static final long CAR_STALE = 10_000;

    void carDoors() {
        stDoors.set(Car.anyOpen() ? Car.openSummary() : "Tout est fermé", "", Car.anyOpen() ? Ui.ACCENT : Ui.TEXT);
    }

    Lamps.Telltales tileTell, vTell;
    int lampsDrawn = -1;

    void renderCar(boolean doorsChanged) {
        long now = System.currentTimeMillis();
        boolean fresh = now - Car.lastBody < CAR_STALE;
        boolean speedFresh = now - Car.speedAt() < CAR_STALE;
        boolean lampsChanged = Lamps.refresh(headlightOn) || Lamps.state != lampsDrawn;
        lampsDrawn = Lamps.state;
        boolean turning = Car.turnLeftNow() || Car.turnRightNow();
        if (tileTell != null) tileTell.update();
        if (vTell != null) vTell.update();
        night.render();
        if (lampsChanged || turning) {
            Car.headlights = Lamps.has(Lamps.PARK) || Lamps.has(Lamps.LOW) || Lamps.has(Lamps.HIGH);
            doorsChanged = true;   // redraw the car
        }
        String spd = speedFresh && Car.speed >= 0 ? String.valueOf(Car.speed) : "--";
        if (carTileSpeed != null) carTileSpeed.setText(spd);
        renderCarTileValues();
        if (carTileText != null) {
            carTileText.setText(Bench.active ? "Essai en cours" : Car.anyOpen() ? Car.openSummary()
                    : String.format(Locale.FRANCE, "Trajet %.1f km", Car.tripKm));
            carTileText.setTextColor(Car.anyOpen() ? Ui.ACCENT : Ui.TEXT_2);
        }
        if (doorsChanged && carTileTop != null) carTileTop.invalidate();
        updateScene();
        radarUi.run();
        if (carTile3d != null) { carTile3d.setLamps(Lamps.state); carTile3d.setOpen(Car.open); }
        if (carPanel == null || carPanel.getVisibility() != View.VISIBLE) return;
        boolean rpmFresh = now - Car.lastRpm < CAR_STALE;
        boolean obdFresh = now - Obd.lastObd < 10_000;
        boolean moving = speedFresh && Car.speed >= 5;
        int rpmNow = rpmFresh && Car.rpm >= 0 ? Car.rpm : -1;
        carGauge.set(spd, "km/h", rpmNow, (rpmNow >= 0 ? rpmNow + " tr/min" : "-- tr/min")
                + (speedFresh && !Car.speedSource.isEmpty() ? "  ·  " + Car.speedSource : ""));
        String gear = Car.gearName();
        stGear.set(gear, "");
        renderCarTabs(now, spd, gear, rpmNow, obdFresh);
        if (Car.fuelKnown()) {
            float l100 = Car.fuelL100();
            if (moving && l100 >= 0) stFuel.set(String.format(Locale.FRANCE, "%.1f", Math.min(99.9f, l100)), "L/100");
            else stFuel.set(String.format(Locale.FRANCE, "%.1f", Car.fuelLh), "L/h");
        } else stFuel.set("--", "");

        renderTank(stTank, tankBar, tankNote);
        carDoors();
        if (doorsChanged) carTop.invalidate();

        String lt = Lamps.summary();
        if ((fresh || Car.canFresh()) && Car.handbrake) lt += " · frein à main";
        stLights.set(lt, "", Car.headlights ? Ui.TEXT : Ui.TEXT_2);

        // trip
        long min = Car.tripDriveMs / 60_000;
        stTripKm.set(Car.tripKm < 100 ? String.format(Locale.FRANCE, "%.1f", Car.tripKm) : String.valueOf(Math.round(Car.tripKm)), "km");
        if (min >= 60) stTripTime.set((min / 60) + ":" + String.format(Locale.FRANCE, "%02d", min % 60), "h");
        else stTripTime.set(String.valueOf(min), "min");
        int avg = Car.avgSpeed();
        stTripAvg.set(avg > 0 ? String.valueOf(avg) : "--", "km/h");
        stTripMax.set(Car.tripMax > 0 ? String.valueOf(Car.tripMax) : "--", "km/h");
        float tl = Car.tripL100();
        stTripFuel.set(tl > 0 ? String.format(Locale.FRANCE, "%.1f", tl) : "--", "L/100");

        // engine
        if (!obdFresh && Car.canFresh()) carEngineMsg.setText("CAN   ·   turbo, charge, air et rampe attendent l'OBD");
        else if (!obdFresh) carEngineMsg.setText(Obd.status.equals("connecté") ? "en attente du calculateur" : "OBD " + Obd.status);
        else carEngineMsg.setText(Car.canFresh() ? "CAN et OBD" : "OBD");
        boolean e = obdFresh;
        int wc = Car.water();
        stWater.set(wc > -40 ? String.valueOf(wc) : "--", "°C", wc >= 105 ? Ui.ACCENT : wc > -40 && wc < 60 ? Ui.TEXT_2 : Ui.TEXT);
        stIntake.set(e && Obd.intake > -40 ? String.valueOf(Obd.intake) : "--", "°C");
        float boost = Obd.boostBar();
        stBoost.set(e && !Float.isNaN(boost) ? String.format(Locale.FRANCE, "%.2f", Math.max(0f, boost)) : "--", "bar");
        stLoad.set(e && Obd.load >= 0 ? String.valueOf(Obd.load) : "--", "%");
        stAir.set(e && Obd.maf >= 0 ? String.format(Locale.FRANCE, "%.0f", Obd.maf) : "--", "g/s");
        stRail.set(e && Obd.railBar > 0 ? String.valueOf(Obd.railBar) : "--", "bar");

        float batteryV = battery();
        // the MCU publishes the supply voltage x10 in sys.qf.update_battery_power (136 = 13.6 V)
        if (batteryV > 0) {
            stBatt.set(String.format(Locale.FRANCE, "%.1f V", batteryV),
                    batteryV >= 13.2f ? "en charge" : batteryV < 11.9f ? "faible" : rpmNow > 0 ? "" : "moteur coupé",
                    batteryV < 11.9f ? Ui.ACCENT : Ui.TEXT);
        } else stBatt.set("--", "");

        String st;
        if (Car.lastBody == 0 && Car.lastDoors == 0) {
            st = carSharing
                    ? "En attente du boîtier CAN (contact mis ; ouvre une porte pour tester)."
                    : "Nyx n'a pas encore accès aux données CAN. Une fois : adb shell pm grant dev.noir.launcher android.permission.WRITE_SECURE_SETTINGS";
        } else {
            st = "Boîtier CAN : vitesse " + ago(Car.lastBody) + ", portes " + ago(Car.lastDoors) + "   ·   " + Car.lastFrame;
        }
        if (Car.odometer > 0) st = "Compteur " + Math.round(Car.odometer) + " km   ·   " + st;
        carStatus.setText(st);
    }

    View buildCarTile(TileGrid.Tile t) {
        LinearLayout c = new LinearLayout(this);
        c.setBackground(Ui.card());
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCar(true); }
        });
        if (t.w >= 2 && t.h >= 2) return buildCarTile3d(t, c);
        carTileTop = new Car.TopView(this);
        if (t.w == 1 && t.h == 1) {
            c.setPadding(Ui.u(8), Ui.u(8), Ui.u(8), Ui.u(8));
            c.addView(carTileTop, new LinearLayout.LayoutParams(-1, -1));
            return c;
        }
        boolean vertical = t.w == 1;
        c.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        c.setPadding(Ui.u(18), Ui.u(14), Ui.u(18), Ui.u(14));
        c.addView(carTileTop, vertical ? new LinearLayout.LayoutParams(-1, 0, 1f) : new LinearLayout.LayoutParams(0, -1, 0.8f));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(vertical ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        LinearLayout sp = new LinearLayout(this);
        sp.setGravity(Gravity.BOTTOM);
        carTileSpeed = Ui.text(this, Ui.light, vertical ? 44 : 64, Ui.TEXT);
        sp.addView(carTileSpeed);
        TextView kmh = Ui.text(this, Ui.medium, 15, Ui.TEXT_2);
        kmh.setText("km/h");
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
        kl.leftMargin = Ui.u(6); kl.bottomMargin = Ui.u(8);
        sp.addView(kmh, kl);
        info.addView(sp);
        carTileText = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
        carTileText.setSingleLine(false);
        carTileText.setMaxLines(3);
        if (vertical) carTileText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = Ui.u(6);
        if (t.h >= 2 || !vertical) info.addView(carTileText, tl);
        LinearLayout.LayoutParams il = vertical ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1.2f);
        if (!vertical) il.leftMargin = Ui.u(14);
        c.addView(info, il);
        renderCar(true);
        return c;
    }

    // ---- values the car widget can show (chosen by the user, in order)
    static final String[][] METRICS = {
            { "speed", "Vitesse" }, { "fuel", "Conso instantanée" }, { "rpm", "Régime" }, { "gear", "Rapport" },
            { "water", "Température d'eau" }, { "boost", "Turbo" }, { "batt", "Batterie" }, { "intake", "Température d'admission" },
            { "load", "Charge moteur" }, { "air", "Débit d'air" }, { "rail", "Pression de rampe" },
            { "tripkm", "Distance du trajet" }, { "tripavg", "Moyenne du trajet" }, { "tripfuel", "Conso moyenne du trajet" }, { "tripcost", "Coût du trajet" },
            { "triptime", "Durée du trajet" }, { "doors", "Ouvertures" },
            { "heading", "Cap (GPS)" }, { "alt", "Altitude (GPS)" },
            { "ext", "Température extérieure (ESP32)" }, { "tank", "Niveau de carburant (ESP32)" }, { "range", "Autonomie (ESP32)" }, { "odo", "Kilométrage (ESP32)" },
            { "crank", "Batterie au dernier démarrage (ESP32)" }, { "phone", "Batterie de l'iPhone (ESP32)" } };
    static final String DEFAULT_CAR_VALUES = "speed,fuel,water";
    final List<String> carTileKeys = new ArrayList<>();
    final List<Stat> carTileStats = new ArrayList<>();

    static String metricLabel(String k) {
        for (String[] m : METRICS) if (m[0].equals(k)) return m[1];
        return k;
    }

    /** value, unit, short label */
    String[] metric(String k) {
        long now = System.currentTimeMillis();
        boolean obd = now - Obd.lastObd < 10_000, rpmF = now - Car.lastRpm < CAR_STALE, spF = now - Car.speedAt() < CAR_STALE;
        switch (k) {
            case "speed": return new String[] { spF && Car.speed >= 0 ? String.valueOf(Car.speed) : "--", "km/h", "Vitesse" };
            case "rpm": return new String[] { rpmF && Car.rpm >= 0 ? String.valueOf(Car.rpm) : "--", "tr/min", "Régime" };
            case "gear": return new String[] { Car.gearName(), "", "Rapport" };
            case "fuel": {
                if (!Car.fuelKnown()) return new String[] { "--", "", "Conso ≈" };
                float l100 = Car.fuelL100();
                if (Car.speed >= 5 && l100 >= 0) return new String[] { String.format(Locale.FRANCE, "%.1f", Math.min(99.9f, l100)), "L/100", "Conso ≈" };
                return new String[] { String.format(Locale.FRANCE, "%.1f", Car.fuelLh), "L/h", "Conso ≈" };
            }
            case "water": return new String[] { Car.water() > -40 ? String.valueOf(Car.water()) : "--", "°C", "Eau" };
            case "boost": { float b = Obd.boostBar(); return new String[] { obd && !Float.isNaN(b) ? String.format(Locale.FRANCE, "%.2f", Math.max(0f, b)) : "--", "bar", "Turbo" }; }
            case "batt": { float batteryV = battery(); return new String[] { batteryV > 0 ? String.format(Locale.FRANCE, "%.1f", batteryV) : "--", "V", "Batterie" }; }
            case "intake": return new String[] { obd && Obd.intake > -40 ? String.valueOf(Obd.intake) : "--", "°C", "Admission" };
            case "load": return new String[] { obd && Obd.load >= 0 ? String.valueOf(Obd.load) : "--", "%", "Charge" };
            case "air": return new String[] { obd && Obd.maf >= 0 ? String.format(Locale.FRANCE, "%.0f", Obd.maf) : "--", "g/s", "Air" };
            case "rail": return new String[] { obd && Obd.railBar > 0 ? String.valueOf(Obd.railBar) : "--", "bar", "Rampe" };
            case "tripkm": return new String[] { Car.tripKm < 100 ? String.format(Locale.FRANCE, "%.1f", Car.tripKm) : String.valueOf(Math.round(Car.tripKm)), "km", "Trajet" };
            case "tripavg": { int a = Car.avgSpeed(); return new String[] { a > 0 ? String.valueOf(a) : "--", "km/h", "Moyenne" }; }
            case "tripfuel": { float l = Car.tripL100(); return new String[] { l > 0 ? String.format(Locale.FRANCE, "%.1f", l) : "--", "L/100", "Conso trajet" }; }
            case "tripcost": { double e = fills.cost(Car.tripFuelL); return new String[] { e >= 0 ? String.format(Locale.FRANCE, "%.2f", e) : "--", "€", "Coût ≈" }; }
            case "triptime": { long m = Car.tripDriveMs / 60_000; return m >= 60 ? new String[] { (m / 60) + ":" + String.format(Locale.FRANCE, "%02d", m % 60), "h", "Durée" } : new String[] { String.valueOf(m), "min", "Durée" }; }
            case "ext": return new String[] { Esp.linked() && !Float.isNaN(Esp.ext) ? String.format(Locale.FRANCE, "%.1f", Esp.ext) : "--", "°C", "Extérieur" };
            case "tank": { boolean l = tankLitres(); return new String[] { Tank.value(tankPct(), l), l ? "L" : "%", "Carburant" }; }
            case "range": { int own = Car.range(), r = own > 0 ? own : Tank.range(tankPct(), usualL100()); return new String[] { r >= 0 ? String.valueOf(r) : "--", "km", "Autonomie ≈" }; }
            case "phone": { int b = Tel.battery(); return new String[] { b < 0 ? "--" : String.valueOf(b), "%", "iPhone" }; }
            case "crank": { Starts.Start s = extras.starts().last(); return new String[] { s == null ? "--" : String.format(Locale.FRANCE, "%.1f", s.low), "V", "Au démarrage" }; }
            case "odo": return new String[] { Esp.km > 0 ? String.format(Locale.FRANCE, "%,d", Esp.km) : "--", "km", "Compteur" };
            case "heading": return new String[] { Compass.heading >= 0 ? Boot.point(Compass.heading) : "--", Compass.heading >= 0 ? Math.round(Compass.heading) % 360 + "°" : "", "Cap" };
            case "alt": return new String[] { Compass.altKnown() ? String.valueOf(Math.round(Compass.rawAlt + prefs.getInt("altOffset", -48))) : "--", "m", "Altitude" };
            case "doors": return new String[] { Car.anyOpen() ? "Ouvert" : "Fermé", "", "Ouvrants" };
        }
        return new String[] { "--", "", k };
    }

    /** The home screen with nothing open over it. */
    boolean atHome() {
        ViewGroup root = (ViewGroup) findViewById(android.R.id.content);
        return carPanel != null && carPanel.getVisibility() != View.VISIBLE && settings.getVisibility() != View.VISIBLE
                && drawer.getVisibility() != View.VISIBLE && editBar.getVisibility() != View.VISIBLE && benchLayer == null
                && menuLayer == null && root.getChildCount() == 1;
    }

    void renderCarTileValues() {
        renderValues(carTileKeys, carTileStats);
        for (int j = 0; j + 1 < valTiles.size(); j += 2) renderValues(valTiles.get(j), valTiles.get(j + 1));
    }

    @SuppressWarnings("unchecked")
    void renderValues(List keys, List stats) {
        for (int i = 0; i < stats.size() && i < keys.size(); i++) {
            String key = (String) keys.get(i);
            String[] m = metric(key);
            boolean alert = key.equals("doors") && Car.anyOpen();
            ((Stat) stats.get(i)).set(m[0], m[1], alert ? Ui.ACCENT : Ui.TEXT);
        }
    }

    /** keys list, stats list, keys list, stats list... one pair per "Valeurs voiture" tile */
    final List<List> valTiles = new ArrayList<>();
    static final String DEFAULT_VAL_VALUES = "boost,rpm,intake,load";

    /** Home widget without the 3D: a grid of chosen car values (turbo, rpm, ...). */
    View buildValuesTile(TileGrid.Tile t, int pw, int ph) {
        List<String> keys = new ArrayList<>();
        for (String k : (t.arg.isEmpty() ? DEFAULT_VAL_VALUES : t.arg).split(",")) if (!k.isEmpty()) keys.add(k);
        int max = Math.min(9, t.w * t.h * 2);
        while (keys.size() > max) keys.remove(keys.size() - 1);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card());
        int pad = Ui.u(t.w == 1 || t.h == 1 ? 14 : 22);
        c.setPadding(pad, Ui.u(t.h == 1 ? 10 : 16), pad, Ui.u(t.h == 1 ? 10 : 16));
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCar(true); }
        });
        List<Stat> stats = new ArrayList<>();
        int n = Math.max(1, keys.size());
        int cols = t.w == 1 ? 1 : Math.min(n, t.h == 1 ? n : (t.w >= 3 ? 3 : 2));
        int rows = (n + cols - 1) / cols;
        if (t.h == 1 && t.w == 1) { cols = 1; rows = 1; while (keys.size() > 1) keys.remove(keys.size() - 1); }
        float cellH = (ph - 2 * pad) / (float) rows / Ui.scale, cellW = (pw - 2 * pad) / (float) cols / Ui.scale;
        float size = Math.max(20, Math.min(60, Math.min(cellH * 0.36f, cellW * 0.26f)));
        if (keys.isEmpty()) {
            TextView hint = Ui.text(this, Ui.medium, 15, Ui.TEXT_3);
            hint.setText("Aucune valeur");
            hint.setSingleLine(false);
            c.setGravity(Gravity.CENTER);
            c.addView(hint);
        }
        int i = 0;
        for (int r = 0; r < rows && i < keys.size(); r++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int k = 0; k < cols; k++) {
                if (i < keys.size()) {
                    Stat st = stat(metric(keys.get(i))[2], size);
                    st.v.setSingleLine(true); st.v.setMaxLines(1);
                    st.centre();
                    stats.add(st);
                    row.addView(st.root, new LinearLayout.LayoutParams(0, -2, 1f));
                } else row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                i++;
            }
            c.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        valTiles.add(keys); valTiles.add(stats);
        renderValues(keys, stats);
        return c;
    }

    /** Multi-choice list: tap to add / remove; the numbers give the order on the widget. */
    void pickCarValues(final TileGrid.Tile t) {
        final List<String> sel = new ArrayList<>();
        final boolean vals = t.type.equals("values");
        for (String k : (t.arg.isEmpty() ? (vals ? DEFAULT_VAL_VALUES : DEFAULT_CAR_VALUES) : t.arg).split(",")) if (!k.isEmpty()) sel.add(k);
        final FrameLayout root = (FrameLayout) findViewById(android.R.id.content);
        final FrameLayout layer = new FrameLayout(this);
        layer.setBackgroundColor(Ui.BG);
        layer.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(26), Ui.u(40), 0);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, Ui.light, 34, Ui.TEXT);
        title.setText(vals ? "Valeurs du widget" : "Valeurs du widget Voiture");
        tt.addView(title);
        final TextView sub = Ui.text(this, Ui.medium, 15, Ui.TEXT_2);
        tt.addView(sub);
        head.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView cancel = Ui.text(this, Ui.medium, 18, Ui.TEXT_2);
        cancel.setText("Annuler");
        cancel.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        cancel.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { root.removeView(layer); }
        });
        head.addView(cancel);
        TextView ok = Ui.text(this, Ui.medium, 18, Ui.ON_ACCENT);
        ok.setText("Valider");
        ok.setBackground(Ui.pill(Ui.ACCENT, 0));
        ok.setPadding(Ui.u(26), Ui.u(12), Ui.u(26), Ui.u(12));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                StringBuilder b = new StringBuilder();
                for (String k : sel) { if (b.length() > 0) b.append(','); b.append(k); }
                t.arg = b.toString();
                saveTiles(); renderTiles();
                root.removeView(layer);
            }
        });
        LinearLayout.LayoutParams okl = new LinearLayout.LayoutParams(-2, -2);
        okl.leftMargin = Ui.u(12);
        head.addView(ok, okl);
        col.addView(head);
        ScrollView sv = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            @Override public void run() {
                int mx = vals ? Math.min(9, t.w * t.h * 2) : Math.max(2, Math.min(6, t.w + (t.w >= 3 ? 1 : 0)));
                sub.setText(sel.isEmpty() ? (vals ? "Aucune valeur choisie" : "Aucune valeur : le widget montrera seulement la voiture")
                        : sel.size() + " choisie" + (sel.size() > 1 ? "s" : "") + " · " + mx + " max à cette taille (agrandis le widget pour plus)");
                list.removeAllViews();
                for (final String[] m : METRICS) {
                    LinearLayout r = new LinearLayout(MainActivity.this);
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(Ui.u(10), Ui.u(14), Ui.u(10), Ui.u(14));
                    r.setBackground(Ui.pressable(null, Ui.u(12)));
                    int pos = sel.indexOf(m[0]);
                    TextView badge = Ui.text(MainActivity.this, Ui.semibold, 16, pos >= 0 ? Ui.ON_ACCENT : Ui.TEXT_3);
                    badge.setGravity(Gravity.CENTER);
                    badge.setText(pos >= 0 ? String.valueOf(pos + 1) : "");
                    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                    g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                    if (pos >= 0) g.setColor(Ui.ACCENT); else g.setStroke(Math.max(1, Ui.u(1.5f)), Ui.PILL_EDGE);
                    badge.setBackground(g);
                    r.addView(badge, new LinearLayout.LayoutParams(Ui.u(34), Ui.u(34)));
                    TextView name = Ui.text(MainActivity.this, Ui.regular, 21, Ui.TEXT);
                    name.setText(m[1]);
                    LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
                    nl.leftMargin = Ui.u(18);
                    r.addView(name, nl);
                    String[] v = metric(m[0]);
                    TextView now = Ui.text(MainActivity.this, Ui.medium, 17, Ui.TEXT_2);
                    now.setText(v[0] + (v[1].isEmpty() ? "" : " " + v[1]));
                    r.addView(now);
                    r.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (sel.contains(m[0])) sel.remove(m[0]); else sel.add(m[0]);
                            refresh[0].run();
                        }
                    });
                    list.addView(r, new LinearLayout.LayoutParams(-1, -2));
                    View sep = new View(MainActivity.this);
                    sep.setBackgroundColor(Ui.CARD_EDGE);
                    list.addView(sep, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.u(1))));
                }
            }
        };
        refresh[0].run();
        sv.addView(list);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1f);
        sl.topMargin = Ui.u(14);
        col.addView(sv, sl);
        layer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        cover(layer);
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Home widget: the car in 3D on its turntable (drag to turn, tap to open), with its status. */
    View buildCarTile3d(TileGrid.Tile t, LinearLayout unused) {
        FrameLayout f = new FrameLayout(this);
        // with a card of its own (see HomeLook) there is no telling its colour
        int ground = HomeLook.carded(t) ? 0 : Ui.ground3d();
        f.setBackground(ground == 0 ? Ui.card() : Ui.card3d());
        int in = Ui.u(3);
        FrameLayout glBox = new FrameLayout(this);
        glBox.setPadding(in, Ui.u(t.h >= 3 ? 54 : 40), in, Ui.u(t.h >= 3 ? 46 : 34));
        carTileTop = null;
        carTile3d = new Car3DView(this, ground);
        carTile3d.compact = true;
        carTile3d.onTap = new Runnable() { @Override public void run() { showCar(true); } };
        glBox.addView(carTile3d, new FrameLayout.LayoutParams(-1, -1));
        f.addView(glBox, new FrameLayout.LayoutParams(-1, -1));
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCar(true); }
        });
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(Ui.u(22), Ui.u(14), Ui.u(18), 0);
        TextView name = Ui.text(this, Ui.medium, 20, Ui.TEXT);
        name.setText(carName());
        if (name.length() > 0) head.addView(name);
        carTileText = Ui.text(this, Ui.medium, 14, Ui.TEXT_2);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.u(3);
        head.addView(carTileText, tl);
        f.addView(head, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        tileTell = new Lamps.Telltales(this);
        FrameLayout.LayoutParams ttl = new FrameLayout.LayoutParams(Ui.u(t.w >= 3 ? 210 : 150), Ui.u(24), Gravity.TOP | Gravity.END);
        ttl.topMargin = Ui.u(18); ttl.rightMargin = Ui.u(20);
        f.addView(tileTell, ttl);
        // chosen values along the bottom
        carTileKeys.clear(); carTileStats.clear();
        for (String k : (t.arg.isEmpty() ? DEFAULT_CAR_VALUES : t.arg).split(",")) if (!k.isEmpty()) carTileKeys.add(k);
        int maxVals = Math.max(2, Math.min(6, t.w + (t.w >= 3 ? 1 : 0)));
        while (carTileKeys.size() > maxVals) carTileKeys.remove(carTileKeys.size() - 1);
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.BOTTOM);
        foot.setPadding(Ui.u(22), 0, Ui.u(14), Ui.u(12));
        float vs = carTileKeys.size() <= 3 ? 30 : 24;
        for (String k : carTileKeys) {
            Stat st = stat(metric(k)[2], vs);
            carTileStats.add(st);
            foot.addView(st.root, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        f.addView(foot, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        glBox.setPadding(in, Ui.u(t.h >= 3 ? 54 : 40), in, Ui.u(carTileKeys.isEmpty() ? 30 : (t.h >= 3 ? 74 : 62)));
        carTileSpeed = null;
        renderCar(true);
        FrameLayout.LayoutParams eyl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        eyl.rightMargin = Ui.u(14); eyl.bottomMargin = Ui.u(t.h >= 3 ? 70 : 52);
        f.addView(topButton(carTile3d, true), eyl);
        tileEye.setVisibility(View.GONE);      // only while the parking sensors talk
        radarUi.run();
        return f;
    }

    // ------------------------------------------------------------------ home grid (tiles)

    TileGrid grid;
    final HomeLook looks = new HomeLook(this);
    final List<TileGrid.Tile> tiles = new ArrayList<>();
    LinearLayout editBar;
    int mediaH, mediaW;
    android.appwidget.AppWidgetHost widgetHost;
    android.appwidget.AppWidgetManager widgetManager;
    static final int REQ_BIND = 11, REQ_CONFIGURE = 12, REQ_RECORD = 13, REQ_RESTORE = 14;
    static final int REQ_BOOT_LOGO = 91, REQ_BOOT_ANIM = 92;
    int pendingWidget = -1;

    static final String[][] KINDS = {
            // type, label, default w, default h, min w, min h
            { "clock", "Horloge", "3", "2", "2", "1" },
            { "weather", "Météo", "3", "2", "2", "1" },
            { "media", "Musique", "4", "4", "3", "2" },
            { "nav", "Navigation", "2", "2", "1", "1" },
            { "car", "Voiture", "2", "2", "1", "1" },
            { "values", "Valeurs voiture", "2", "2", "1", "1" },
            { "essai", "Essai moteur", "3", "2", "2", "2" },
            { "chrono", "Chrono", "2", "2", "2", "1" },
            { "lasttrip", "Dernier trajet", "3", "2", "2", "1" },
            { "fills", "Carnet de pleins", "3", "2", "2", "1" },
            { "compass", "Boussole et altitude", "2", "2", "1", "1" },
            { "guide", "Guidage CarPlay", "3", "2", "2", "1" },
            { "livi", "Raccourcis CarPlay", "3", "2", "1", "1" },
            { "livimedia", "Musique CarPlay", "4", "3", "2", "2" },
            { "dash", "Dashcam", "3", "2", "2", "1" },
            { "app", "Raccourci d'appli", "1", "1", "1", "1" },
            { "widget", "Widget Android", "3", "2", "1", "1" },
            { "big", "Grand affichage", "2", "2", "1", "1" } };

    static String[] kind(String type) {
        for (String[] k : KINDS) if (k[0].equals(type)) return k;
        return KINDS[0];
    }

    final TileGrid.Listener gridListener = new TileGrid.Listener() {
        @Override public void onGridSized() { renderTiles(); }
        @Override public void onCellTapped(int col, int row) {
            pendingCell = new int[] { col, row };
            addTileMenu(grid);
        }
        @Override public void onTileTapped(TileGrid.Tile t, View v) { tileTapped(v, t); }
        @Override public void onTileDelete(TileGrid.Tile t) { deleteTile(t); }
        @Override public boolean canPlace(TileGrid.Tile t, int x, int y, int w, int h) { return fits(t, x, y, w, h); }
        @Override public int minW(TileGrid.Tile t) { return Integer.parseInt(kind(t.type)[4]); }
        @Override public int minH(TileGrid.Tile t) { return Integer.parseInt(kind(t.type)[5]); }
        @Override public void onTileChanged(TileGrid.Tile t) { saveTiles(); renderTiles(); }
    };

    /** Cell tapped in edit mode: the next added tile goes there if it fits. */
    int[] pendingCell;

    void loadTiles() {
        tiles.clear();
        String saved = prefs.getString(homes.key(), null);
        if (saved == null && !homes.key().equals("tiles")) saved = homes.key().equals("tiles2") ? Homes.SECOND : Homes.MORE;
        if (saved != null) {
            for (String line : saved.split("\n")) {
                TileGrid.Tile t = TileGrid.Tile.decode(line);
                if (t != null) tiles.add(t);
            }
            return;
        }
        tiles.add(new TileGrid.Tile("clock", 0, 0, 3, 2, ""));
        if (prefs.getBoolean("weather", true)) tiles.add(new TileGrid.Tile("weather", 0, 2, 3, 2, ""));
        tiles.add(new TileGrid.Tile("media", 3, 0, 4, 4, ""));
        saveTiles();
    }

    void saveTiles() {
        StringBuilder sb = new StringBuilder();
        for (TileGrid.Tile t : tiles) sb.append(t.encode()).append('\n');
        prefs.edit().putString(homes.key(), sb.toString()).apply();
    }

    boolean fits(TileGrid.Tile self, int x, int y, int w, int h) {
        if (x < 0 || y < 0 || w < 1 || h < 1 || x + w > TileGrid.COLS || y + h > TileGrid.ROWS) return false;
        for (TileGrid.Tile t : tiles) if (t != self && t.overlaps(x, y, w, h)) return false;
        return true;
    }

    boolean hasTile(String type) {
        for (TileGrid.Tile t : tiles) if (t.type.equals(type)) return true;
        return false;
    }

    /** Biggest tile (up to w x h, at least minW x minH) that fits with a corner on the given cell. */
    int[] spotAt(int col, int row, int w, int h, int minW, int minH) {
        int[] best = null;
        for (int ww = w; ww >= minW; ww--)
            for (int hh = h; hh >= minH; hh--)
                for (int ox = 0; ox < ww; ox++)          // the tapped cell may be any cell of the tile
                    for (int oy = 0; oy < hh; oy++)
                        if (fits(null, col - ox, row - oy, ww, hh) && (best == null || ww * hh > best[2] * best[3]))
                            best = new int[] { col - ox, row - oy, ww, hh };
        return best;
    }

    /** First free spot for a w x h tile, shrinking it if needed; null when the grid is full. */
    int[] freeSpot(int w, int h, int minW, int minH) {
        for (int ww = w, hh = h; ww >= minW && hh >= minH; ) {
            for (int y = 0; y + hh <= TileGrid.ROWS; y++)
                for (int x = 0; x + ww <= TileGrid.COLS; x++)
                    if (fits(null, x, y, ww, hh)) return new int[] { x, y, ww, hh };
            if (ww > minW && ww >= hh) ww--; else if (hh > minH) hh--; else ww--;
        }
        return null;
    }

    void renderTiles() {
        if (grid == null || grid.getWidth() == 0) return;
        grid.removeAllViews();
        grid.editing = editBar != null && editBar.getVisibility() == View.VISIBLE;
        grid.invalidate();
        date = null; wTemp = null; wDesc = null; weatherTile = null; mediaWave = null; mediaPane = null; mediaTitle = null; mediaProgressRow = null; playBtn = null;
        carTileSpeed = null; carTileTop = null; carTileText = null; carTileStats.clear(); carTileKeys.clear(); valTiles.clear(); tileTell = null; tileEye = null; tileDist = null;
        extras.clearTiles();
        if (carTile3d != null) { try { carTile3d.onPause(); } catch (Exception ignored) {} carTile3d = null; }
        for (final TileGrid.Tile t : tiles) {
            View v;
            int pw = grid.pxW(t.w), ph = grid.pxH(t.h);
            String[] k = kind(t.type);
            float base = Ui.scale;
            // Each tile picks a layout for its size class, designed at a reference size (in cells);
            // it is then scaled to the real size (sizes inside are in 720p units).
            int[] rs = refSize(t);
            float ref = Math.min(pw / (float) grid.pxW(rs[0]), ph / (float) grid.pxH(rs[1]));
            if (t.type.equals("media") && t.h > 2) ref = pw / (float) grid.pxW(4);   // tall player: art fills the height
            Ui.scale = base * Math.max(0.7f, Math.min(1.35f, ref));
            float zoom = HomeLook.zoom(t);
            try {
                v = buildTile(t, Math.round(pw / zoom), Math.round(ph / zoom));
            } finally {
                Ui.scale = base;
            }
            if (v == null) continue;
            TileFrame f = new TileFrame(this);
            looks.place(f, v, t);
            f.onLong = new Runnable() { @Override public void run() { setEditing(true); } };
            f.editing = grid.editing;
            if (grid.editing) f.addView(editOverlay(t), new FrameLayout.LayoutParams(-1, -1));
            grid.addView(f, new TileGrid.LP(t));
        }
        if (wTemp != null && lastWeather != null) renderWeather(lastWeather);
        updateDate();
        renderMedia();
        updateDoorPopup();
        if (arriving) { arriving = false; Motion.arrive(grid, 45, arrivingFrom); arrivingFrom = 0; }
    }

    /** the tiles come in one by one: at start and when the home screen changes */
    boolean arriving = true;
    /** the side the next home screen comes from: 1 right, -1 left, 0 below */
    int arrivingFrom;

    /** Size class of a tile for clock / weather: full, tall (1 column), wide (1 row), square (2x2). */
    static String shape(TileGrid.Tile t) {
        if (t.h == 1) return "row";
        if (t.w == 1) return "col";
        if (t.w == 2) return "square";
        return "full";
    }

    /** Cells the chosen layout is designed for. */
    int[] refSize(TileGrid.Tile t) {
        String sh = shape(t);
        switch (t.type) {
            case "clock": case "weather":
                if (sh.equals("row")) return new int[] { t.w >= 3 ? 3 : t.w, 1 };
                if (sh.equals("col")) return new int[] { 1, Math.min(t.h, 2) };
                if (sh.equals("square")) return new int[] { 2, 2 };
                return new int[] { 3, 2 };
            case "big": case "values": case "essai": case "chrono": case "lasttrip": case "fills": case "compass": case "guide": case "livi": case "livimedia": case "dash":
                return new int[] { t.w, t.h };
            case "car":
                if (t.w == 1 && t.h == 1) return new int[] { 1, 1 };
                if (t.w == 1) return new int[] { 1, 2 };
                return new int[] { t.w >= 3 ? 3 : 2, 2 };
            case "nav":
                if (t.w == 1 && t.h == 1) return new int[] { 1, 1 };
                if (t.h == 1) return new int[] { 2, 1 };
                if (t.w == 1) return new int[] { 1, 2 };
                return new int[] { 2, 2 };
            case "media":
                return new int[] { 4, t.h <= 2 ? 2 : 4 };
            case "app":
                return t.w >= 2 && t.h >= 2 ? new int[] { 2, 2 } : new int[] { 1, 1 };
        }
        String[] k = kind(t.type);
        return new int[] { Integer.parseInt(k[2]), Integer.parseInt(k[3]) };
    }

    View buildTile(TileGrid.Tile t, int pw, int ph) {
        switch (t.type) {
            case "clock": return buildClock(t);
            case "weather": return buildWeather(t);
            case "media": mediaH = ph; mediaW = pw; return buildMedia(t.h <= 2);
            case "nav": return buildNavTile(t);
            case "car": return buildCarTile(t);
            case "values": return buildValuesTile(t, pw, ph);
            case "big": return looks.big(t);
            case "essai": return extras.essaiTile(t);
            case "chrono": return extras.chronoTile(t);
            case "lasttrip": return extras.tripTile(t);
            case "fills": return fills.tile(t);
            case "guide": {
                GuideView v = new GuideView(this, t.arg);
                v.setBackground(Ui.card());
                v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) {
                    if (prefs.getInt("navTap", 0) == 1) openLivi(); else navScreen.show(); } });
                return v;
            }
            case "livi": return livi.tile(t, pw, ph);
            case "livimedia": return livi.playerTile(t);
            case "dash": return dashScreen.tile();
            case "compass": {
                Compass v = new Compass(this, t.arg, prefs.getInt("altOffset", -48));
                v.setBackground(Ui.card());
                return v;
            }
            case "app": return buildAppTile(t);
            case "widget": return buildWidgetTile(t, pw, ph);
        }
        return null;
    }

    /** Lets a long press anywhere on a tile open the edit mode, even over buttons. */
    static final class TileFrame extends FrameLayout {
        Runnable onLong;
        private final Runnable fire = new Runnable() {
            @Override public void run() {
                fired = true;
                release();
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                if (onLong != null) onLong.run();
            }
        };
        private float dx, dy;
        private boolean fired;
        TileFrame(Context c) { super(c); }
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    fired = false; dx = e.getX(); dy = e.getY();
                    if (!editing) { postDelayed(fire, 450); Motion.hold(this, dx, dy); }
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getX() - dx) > Ui.u(16) || Math.abs(e.getY() - dy) > Ui.u(16)) { removeCallbacks(fire); release(); }
                    break;
                case android.view.MotionEvent.ACTION_UP: case android.view.MotionEvent.ACTION_CANCEL:
                    removeCallbacks(fire); release(); break;
            }
            return fired;   // after a long press, swallow the rest so the tile's button doesn't fire
        }
        boolean editing;
        void release() { Motion.letGo(this); }
        @Override public void requestDisallowInterceptTouchEvent(boolean d) {
            // a child (the 3D car) took the drag: no long press then
            if (d) { removeCallbacks(fire); release(); }
            super.requestDisallowInterceptTouchEvent(d);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            // Reached when no button inside took the touch (empty part of a tile).
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) { removeCallbacks(fire); release(); }
            return !editing;   // in edit mode let the grid receive taps (to drop a moved tile)
        }
    }

    View editOverlay(final TileGrid.Tile t) {
        FrameLayout o = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Ui.EDIT_VEIL & 0xFFFFFF | 0xE6000000);       // the name is read over what the widget shows
        g.setCornerRadius(Ui.cardRadius());
        g.setStroke(Math.max(2, Ui.u(2)), Ui.ACCENT);
        o.setBackground(g);
        TextView l = Ui.text(this, Ui.medium, 17, Ui.TEXT);
        l.setText(tileLabel(t) + "\n" + t.w + " × " + t.h);
        l.setGravity(Gravity.CENTER);
        l.setSingleLine(false);
        l.setMaxLines(3);
        l.setPadding(Ui.u(10), 0, Ui.u(10), 0);
        o.addView(l, new FrameLayout.LayoutParams(-1, -1));
        return o;
    }

    String tileLabel(TileGrid.Tile t) {
        if (t.type.equals("app") || t.type.equals("nav")) {
            App a = find(t.arg);
            if (a != null) return (t.type.equals("nav") ? "Navigation : " : "") + a.label;
        }
        if (t.type.equals("widget") && widgetManager != null) {
            try {
                android.appwidget.AppWidgetProviderInfo i = widgetManager.getAppWidgetInfo(Integer.parseInt(t.arg));
                if (i != null) return i.label;
            } catch (Exception ignored) {}
        }
        return kind(t.type)[1];
    }

    /** Tap on a tile in edit mode: what it shows and how it looks. */
    void tileTapped(View anchor, final TileGrid.Tile t) { looks.menu(t); }

    void deleteTile(final TileGrid.Tile t) {
        tiles.remove(t);
        if (t.type.equals("widget") && widgetHost != null) {
            try { widgetHost.deleteAppWidgetId(Integer.parseInt(t.arg)); } catch (Exception ignored) {}
        }
        saveTiles(); renderTiles();
    }

    View buildEditBar() {
        editBar = new LinearLayout(this);
        editBar.setOrientation(LinearLayout.VERTICAL);
        editBar.setGravity(Gravity.CENTER_HORIZONTAL);
        editBar.setVisibility(View.GONE);
        editBar.setClickable(true);
        editBar.setPadding(Ui.u(10), Ui.u(16), Ui.u(10), Ui.u(16));
        editBar.setBackground(Ui.card3d());
        String[] icons = { "+", "⚙", "✓" };
        String[] labels = { "Ajouter", "Réglages", "Terminé" };
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            boolean main = i == 2;
            if (i == 2) {
                View sp = new View(this);
                editBar.addView(sp, new LinearLayout.LayoutParams(1, 0, 1f));
            }
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, Ui.u(14), 0, Ui.u(14));
            b.setBackground(main ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
            TextView ic = Ui.text(this, Ui.light, 40, main ? Ui.ON_ACCENT : Ui.TEXT);
            ic.setText(icons[i]);
            ic.setGravity(Gravity.CENTER);
            b.addView(ic);
            TextView lb = Ui.text(this, Ui.medium, 13, main ? Ui.ON_ACCENT : Ui.TEXT_2);
            lb.setText(labels[i]);
            lb.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.topMargin = Ui.u(4);
            b.addView(lb, ll);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (which == 0) { pendingCell = null; addTileMenu(v); }
                    else if (which == 1) showSettings(true);
                    else setEditing(false);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i == 1) lp.topMargin = Ui.u(12);
            editBar.addView(b, lp);
        }
        editBar.setElevation(Ui.u(8));
        return editBar;
    }

    void setEditing(boolean on) {
        pendingCell = null;
        editBar.setVisibility(on ? View.VISIBLE : View.GONE);
        renderTiles();
    }

    void addTileMenu(View anchor) {
        final List<String[]> avail = new ArrayList<>();
        for (String[] k : KINDS) {
            boolean single = k[0].equals("clock") || k[0].equals("weather") || k[0].equals("media") || k[0].equals("car");
            if (!(single && hasTile(k[0]))) avail.add(k);
        }
        String[] labels = new String[avail.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = avail.get(i)[1];
        showMenu(anchor, "Ajouter", labels, new MenuPick() {
            @Override public void pick(int which) {
                final String[] k = avail.get(which);
                if (k[0].equals("app") || k[0].equals("nav")) {
                    pickApp(new AppPick() { @Override public void picked(App a) { addTile(k, a.key()); } });
                } else if (k[0].equals("widget")) {
                    pickWidget();
                } else if (k[0].equals("big")) {
                    if (addTile(k, "")) looks.pickWhat(tiles.get(tiles.size() - 1));
                } else addTile(k, "");
            }
        });
    }

    boolean addTile(String[] k, String arg) {
        int[] spot = null;
        if (pendingCell != null) spot = spotAt(pendingCell[0], pendingCell[1], Integer.parseInt(k[2]), Integer.parseInt(k[3]),
                Integer.parseInt(k[4]), Integer.parseInt(k[5]));
        pendingCell = null;
        if (spot == null) spot = freeSpot(Integer.parseInt(k[2]), Integer.parseInt(k[3]), Integer.parseInt(k[4]), Integer.parseInt(k[5]));
        if (spot == null) { toast("Plus de place : réduis ou supprime un widget"); return false; }
        tiles.add(new TileGrid.Tile(k[0], spot[0], spot[1], spot[2], spot[3], arg));
        saveTiles(); renderTiles();
        return true;
    }

    // ---- simple tiles

    View buildAppTile(TileGrid.Tile t) {
        final App a = find(t.arg);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackground(Ui.card());
        ImageView iv = new ImageView(this);
        if (a != null) iv.setImageDrawable(a.icon);
        int s2 = Ui.u(t.w >= 2 && t.h >= 2 ? 96 : 64);
        c.addView(iv, new LinearLayout.LayoutParams(s2, s2));
        TextView l = Ui.text(this, Ui.medium, 16, Ui.TEXT_2);
        l.setText(a == null ? "Appli absente" : a.label);
        l.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.u(10);
        lp.leftMargin = lp.rightMargin = Ui.u(8);
        c.addView(l, lp);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (a != null) open(a); }
        });
        return c;
    }

    View buildNavTile(TileGrid.Tile t) {
        App a = find(t.arg);
        if (a == null) a = findPackage(LIVI);
        final App target = a;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.card());
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (target != null) open(target); else setEditing(true); }
        });
        if (t.w == 1 || t.h == 1) {
            // small: arrow alone (1x1), arrow + name side by side (1 row) or stacked (1 column)
            boolean row = t.h == 1 && t.w >= 2;
            c.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER);
            c.setPadding(Ui.u(14), Ui.u(14), Ui.u(14), Ui.u(14));
            NavArrow ar = new NavArrow(this);
            int as = Ui.u(t.w == 1 && t.h == 1 ? 72 : 60);
            c.addView(ar, new LinearLayout.LayoutParams(as, as));
            if (t.w > 1 || t.h > 1) {
                TextView nl = Ui.text(this, Ui.semibold, 20, Ui.TEXT);
                nl.setText(target == null ? "Choisir" : target.label);
                nl.setSingleLine(false);
                nl.setMaxLines(2);
                nl.setGravity(row ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
                LinearLayout.LayoutParams nlp = row ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-1, -2);
                if (row) nlp.leftMargin = Ui.u(16); else nlp.topMargin = Ui.u(14);
                c.addView(nl, nlp);
            }
            return c;
        }
        c.setPadding(Ui.u(28), Ui.u(22), Ui.u(22), Ui.u(22));
        c.addView(Ui.label(this, "Navigation", Ui.ACCENT));
        NavArrow arrow = new NavArrow(this);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(Ui.u(64), Ui.u(64));
        al.topMargin = Ui.u(14);
        c.addView(arrow, al);
        TextView l = Ui.text(this, Ui.semibold, 24, Ui.TEXT);
        l.setText(target == null ? "Choisir une appli" : target.label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.u(12);
        c.addView(l, lp);
        return c;
    }

    /** Navigation arrow glyph (turn-by-turn style). */
    static final class NavArrow extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        NavArrow(Context c) { super(c); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setColor(Ui.TEXT);
            android.graphics.Path a = new android.graphics.Path();
            a.moveTo(w * 0.5f, h * 0.08f); a.lineTo(w * 0.88f, h * 0.9f); a.lineTo(w * 0.5f, h * 0.7f); a.lineTo(w * 0.12f, h * 0.9f); a.close();
            c.drawPath(a, p);
        }
    }

    // ---- Android widgets (AppWidgetHost)

    View buildWidgetTile(TileGrid.Tile t, int pw, int ph) {
        int id;
        try { id = Integer.parseInt(t.arg); } catch (NumberFormatException e) { return null; }
        android.appwidget.AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(id);
        FrameLayout box = new FrameLayout(this);
        box.setBackground(Ui.card());
        Ui.roundClip(box, Ui.u(26));
        if (info == null) {
            TextView l = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);
            l.setText("Widget indisponible");
            l.setGravity(Gravity.CENTER);
            box.addView(l, new FrameLayout.LayoutParams(-1, -1));
            return box;
        }
        android.appwidget.AppWidgetHostView hv = widgetHost.createView(getApplicationContext(), id, info);
        hv.setAppWidget(id, info);
        float d = getResources().getDisplayMetrics().density;
        hv.updateAppWidgetSize(null, (int) (pw / d), (int) (ph / d), (int) (pw / d), (int) (ph / d));
        box.addView(hv, new FrameLayout.LayoutParams(-1, -1));
        return box;
    }

    void pickWidget() {
        final List<android.appwidget.AppWidgetProviderInfo> list = widgetManager.getInstalledProviders();
        if (list.isEmpty()) { toast("Aucun widget Android installé"); return; }
        final PackageManager pm = getPackageManager();
        Collections.sort(list, new Comparator<android.appwidget.AppWidgetProviderInfo>() {
            @Override public int compare(android.appwidget.AppWidgetProviderInfo a, android.appwidget.AppWidgetProviderInfo b) {
                return String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm)));
            }
        });
        String[] labels = new String[list.size()];
        for (int i = 0; i < labels.length; i++) {
            android.appwidget.AppWidgetProviderInfo w = list.get(i);
            labels[i] = w.loadLabel(pm) + "  ·  " + appLabel(w.provider.getPackageName());
        }
        pickFromList("Widgets Android", labels, new MenuPick() {
            @Override public void pick(int which) {
                android.appwidget.AppWidgetProviderInfo info = list.get(which);
                pendingWidget = widgetHost.allocateAppWidgetId();
                if (widgetManager.bindAppWidgetIdIfAllowed(pendingWidget, info.provider)) configureWidget(info);
                else {
                    Intent i = new Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND);
                    i.putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget);
                    i.putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
                    try { startActivityForResult(i, REQ_BIND); }
                    catch (Exception e) { toast("Autorisation refusée : voir la commande appwidget grantbind"); }
                }
            }
        });
    }

    void configureWidget(android.appwidget.AppWidgetProviderInfo info) {
        if (info.configure != null) {
            Intent i = new Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE);
            i.setComponent(info.configure);
            i.putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget);
            try { startActivityForResult(i, REQ_CONFIGURE); return; } catch (Exception ignored) {}
        }
        placeWidget(info);
    }

    void placeWidget(android.appwidget.AppWidgetProviderInfo info) {
        float cw = grid.cellW(), ch = grid.cellH(), d = getResources().getDisplayMetrics().density;
        String[] k = kind("widget").clone();
        k[2] = String.valueOf(Math.max(1, Math.min(TileGrid.COLS, (int) Math.ceil((info.minWidth) / cw))));
        k[3] = String.valueOf(Math.max(1, Math.min(TileGrid.ROWS, (int) Math.ceil((info.minHeight) / ch))));
        if (!addTile(k, String.valueOf(pendingWidget))) widgetHost.deleteAppWidgetId(pendingWidget);
        pendingWidget = -1;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_RECORD) {
            if (res == RESULT_OK && data != null) Record.begin(this, res, data); else toast("Enregistrement refusé");
            return;
        }
        if (req == REQ_RESTORE) {
            if (res == RESULT_OK && data != null && data.getData() != null) extras.restore(data.getData());
            return;
        }
        if (req == REQ_BOOT_LOGO || req == REQ_BOOT_ANIM) {
            if (res == RESULT_OK && data != null && data.getData() != null) Demarrage.picked(this, req, data.getData());
            return;
        }
        if (pendingWidget < 0) return;
        if (res != RESULT_OK) { widgetHost.deleteAppWidgetId(pendingWidget); pendingWidget = -1; return; }
        android.appwidget.AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(pendingWidget);
        if (info == null) { pendingWidget = -1; return; }
        if (req == REQ_BIND) configureWidget(info); else placeWidget(info);
    }

    @Override protected void onStart() {
        super.onStart();
        try { widgetHost.startListening(); } catch (Exception ignored) {}
        started = true;
        updateDoorPopup();
        if (carPanel != null && carPanel.getVisibility() == View.VISIBLE) Obd.kick();
    }

    boolean started;
    Boolean popupHidden;

    /** Door window: none while Nyx shows the doors itself (car page, 3D car on the home screen); else Nyx's own (OverDoors), or the unit's. */
    void updateDoorPopup() {
        boolean panel = carPanel != null && carPanel.getVisibility() == View.VISIBLE && carPanel.getTag() != Boolean.FALSE;
        OverDoors.elsewhere = started && (panel || carTile3d != null);
        OverDoors.moved();
        boolean hide = OverDoors.elsewhere || OverDoors.replaces(this, prefs);
        if (popupHidden == null || popupHidden != hide) { popupHidden = hide; Car.hideVendorDoorPopup(this, hide); }
    }

    @Override protected void onStop() {
        super.onStop();
        try { widgetHost.stopListening(); } catch (Exception ignored) {}
        started = false;
        updateDoorPopup();   // the vendor popup is useful outside Noir
    }

    // ---- pickers

    interface AppPick { void picked(App a); }

    void pickApp(final AppPick cb) {
        String[] labels = new String[apps.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = apps.get(i).label;
        pickFromList("Choisir une appli", labels, new MenuPick() {
            @Override public void pick(int which) { cb.picked(apps.get(which)); }
        });
    }

    /** Full-screen scrollable list, for choices too long for the small popup. */
    void pickFromList(String title, String[] items, final MenuPick cb) {
        final FrameLayout root = (FrameLayout) findViewById(android.R.id.content);
        final FrameLayout layer = new FrameLayout(this);
        Ui.page(layer);
        layer.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(26), Ui.u(40), 0);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(this, Ui.light, 36, Ui.TEXT);
        t.setText(title);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = Ui.text(this, Ui.medium, 18, Ui.TEXT);
        close.setText("Annuler");
        close.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        close.setPadding(Ui.u(26), Ui.u(12), Ui.u(26), Ui.u(12));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { root.removeView(layer); }
        });
        head.addView(close);
        col.addView(head);
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            TextView it = Ui.text(this, Ui.regular, 21, Ui.TEXT);
            it.setText(items[i]);
            it.setPadding(Ui.u(10), Ui.u(18), Ui.u(10), Ui.u(18));
            it.setBackground(Ui.pressable(null, Ui.u(12)));
            it.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { root.removeView(layer); cb.pick(which); }
            });
            list.addView(it, new LinearLayout.LayoutParams(-1, -2));
            View sep = new View(this);
            sep.setBackgroundColor(Ui.CARD_EDGE);
            list.addView(sep, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.u(1))));
        }
        sv.addView(list);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1f);
        sl.topMargin = Ui.u(14);
        col.addView(sv, sl);
        layer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        cover(layer);
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        Motion.rise(col);
    }

    // ------------------------------------------------------------------ apps & dock

    void loadApps() {
        final PackageManager pm = getPackageManager();
        new Thread(new Runnable() {
            @Override public void run() {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
                final List<App> list = new ArrayList<>();
                for (ResolveInfo ri : ris) {
                    if (getPackageName().equals(ri.activityInfo.packageName)) continue;
                    App a = new App();
                    a.cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                    CharSequence l = ri.loadLabel(pm);
                    a.label = l == null ? ri.activityInfo.packageName : l.toString().trim();
                    a.icon = ri.loadIcon(pm);
                    list.add(a);
                }
                final Collator col = Collator.getInstance(Locale.FRANCE);
                Collections.sort(list, new Comparator<App>() {
                    @Override public int compare(App x, App y) { return col.compare(x.label, y.label); }
                });
                ui.post(new Runnable() {
                    @Override public void run() {
                        appCache = list;
                        apps.clear();
                        apps.addAll(list);
                        refreshShown();
                        renderTiles();
                        renderDock();
                    }
                });
            }
        }).start();
    }

    App find(String key) {
        for (App a : apps) if (a.key().equals(key)) return a;
        return null;
    }

    App findPackage(String pkg) {
        for (App a : apps) if (a.cn.getPackageName().equals(pkg)) return a;
        return null;
    }

    List<String> dockKeys() {
        List<String> keys = new ArrayList<>();
        String saved = prefs.getString("dock", null);
        if (saved != null) {
            for (String k : saved.split("\n")) if (k.length() > 0) keys.add(k);
            return keys;
        }
        // First run: guess sensible defaults from what is installed on the unit.
        String[][] wanted = {
                { LIVI }, { "radio", "fm" }, { "music", "musique", "media" }, { "bt", "bluetooth", "phone", "dial" },
                { "dsp", "eq", "audio", "sound" }, { "com.fvsm.camera", "camera", "avm" }, { "video", "vidéo" },
                { "com.android.settings", "setting", "réglage", "paramètre" } };
        for (String[] group : wanted) {
            for (App a : apps) {
                String pkg = a.cn.getPackageName().toLowerCase(Locale.ROOT), lab = a.label.toLowerCase(Locale.ROOT);
                boolean hit = false;
                for (String w : group) if (pkg.equals(w) || pkg.contains("." + w) || lab.contains(w)) { hit = true; break; }
                if (hit && !keys.contains(a.key())) { keys.add(a.key()); break; }
            }
        }
        return keys;
    }

    void saveDock(List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append('\n');
        prefs.edit().putString("dock", sb.toString()).apply();
        renderDock();
    }

    void renderDock() {
        dockList.removeAllViews();
        if (apps.isEmpty()) return;
        for (final String id : prefs.getString("dockLivi", "").split(",")) {
            String name = livi.label(id);
            if (name == null) continue;
            TextView b = Ui.text(this, Ui.medium, 13, Ui.TEXT);
            b.setText(name);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(false);
            b.setMaxLines(2);
            b.setPadding(Ui.u(2), 0, Ui.u(2), 0);
            b.setBackground(Ui.pressable(Ui.pill(0, Ui.PILL_EDGE), Ui.u(20)));
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { livi.press(id); } });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Ui.u(64));
            bl.setMargins(Ui.u(8), Ui.u(4), Ui.u(8), Ui.u(6));
            dockList.addView(b, bl);
        }
        final List<String> keys = dockKeys();
        for (final String key : keys) {
            final App a = find(key);
            if (a == null) continue;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(Ui.u(4), Ui.u(12), Ui.u(4), Ui.u(10));
            item.setBackground(Ui.pressable(null, Ui.u(20)));
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            item.addView(iv, new LinearLayout.LayoutParams(Ui.u(58), Ui.u(58)));
            TextView t = Ui.text(this, Ui.medium, 12, Ui.TEXT_2);
            t.setText(shortLabel(a.label));
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(false);
            t.setMaxLines(2);
            t.setLineSpacing(0, 0.95f);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.u(7);
            if (prefs.getBoolean("dockLabels", true)) item.addView(t, tl);
            else item.setPadding(Ui.u(4), Ui.u(14), Ui.u(4), Ui.u(14));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(a); }
            });
            item.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { dockMenu(v, a); return true; }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.leftMargin = lp.rightMargin = Ui.u(8);
            dockList.addView(item, lp);
        }
        if (prefs.getString("dock", null) == null) saveDockSilently(keys);
    }

    /** Dock labels must fit 100 px: drop vendor prefixes and keep two lines at most. */
    static String shortLabel(String l) {
        String s = l.replaceFirst("(?i)^(network|car|my)\\s+", "").trim();
        if (s.equalsIgnoreCase("Bluetooth Music") || s.equalsIgnoreCase("BT Music")) return "Musique BT";
        return s.isEmpty() ? l : s;
    }

    void saveDockSilently(List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append('\n');
        prefs.edit().putString("dock", sb.toString()).apply();
    }

    void dockMenu(View anchor, final App a) {
        showMenu(anchor, a.label, new String[] { "Monter", "Descendre", "Retirer du dock", "Infos sur l'appli" },
                new MenuPick() {
                    @Override public void pick(int which) {
                        List<String> keys = dockKeys();
                        int i = keys.indexOf(a.key());
                        switch (which) {
                            case 0: if (i > 0) { Collections.swap(keys, i, i - 1); saveDock(keys); } break;
                            case 1: if (i >= 0 && i < keys.size() - 1) { Collections.swap(keys, i, i + 1); saveDock(keys); } break;
                            case 2: keys.remove(a.key()); saveDock(keys); break;
                            case 3: launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", a.cn.getPackageName(), null))); break;
                        }
                    }
                });
    }

    void settingsMenu(View anchor) {
        showMenu(anchor, "Nyx", new String[] { "Accent rouge", "Accent blanc et gris", "Changer de launcher" },
                new MenuPick() {
                    @Override public void pick(int which) {
                        if (which == 2) {
                            if (!launch(new Intent(Settings.ACTION_HOME_SETTINGS))) launch(new Intent(Settings.ACTION_SETTINGS));
                            return;
                        }
                        prefs.edit().putString(Ui.theme.key("accent"), which == 0 ? "red" : "white").apply();
                        recreate();
                    }
                });
    }

    interface MenuPick { void pick(int which); }

    FrameLayout menuLayer;

    /** Small black popup card next to the anchor; tap outside to dismiss. */
    /** Behind the gear of the dock: the car and the settings, as two large buttons. */
    void gearMenu(View anchor) {
        final FrameLayout root = (FrameLayout) findViewById(android.R.id.content), layer = menuLayer(root);
        LinearLayout card = menuCard();
        card.setOrientation(LinearLayout.HORIZONTAL);
        int p = Ui.u(12);
        card.setPadding(p, p, p, p);
        String[] names = { "Voiture", "Réglages" };
        int[] kinds = { Ui.Glyph.CAR, Ui.Glyph.SLIDERS };
        for (int i = 0; i < 2; i++) {
            final int which = i;
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Ui.pressable(null, Ui.r(16)));
            b.setContentDescription(names[i]);
            Ui.Glyph g = new Ui.Glyph(this, kinds[i], Ui.TEXT, false);
            g.setBackground(null);
            b.addView(g, new LinearLayout.LayoutParams(Ui.u(84), Ui.u(84)));
            TextView t = Ui.text(this, Ui.medium, 19, Ui.TEXT);
            t.setText(names[i]);
            b.addView(t, new LinearLayout.LayoutParams(-2, -2));
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { root.removeView(layer); menuLayer = null; if (which == 0) showCar(true); else showSettings(true); }
            });
            card.addView(b, new LinearLayout.LayoutParams(Ui.u(156), Ui.u(150)));
        }
        placeMenu(root, layer, card, anchor, p * 2 + Ui.u(312));
    }

    FrameLayout menuLayer(final FrameLayout root) {
        if (menuLayer != null) root.removeView(menuLayer);
        final FrameLayout layer = new FrameLayout(this);
        menuLayer = layer;
        layer.setBackgroundColor(Ui.SCRIM);
        layer.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { root.removeView(layer); menuLayer = null; }
        });
        return layer;
    }

    LinearLayout menuCard() {
        LinearLayout card = new LinearLayout(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Ui.MENU_BG);
        bg.setCornerRadius(Ui.r(22));
        bg.setStroke(Math.max(1, Ui.u(1)), Ui.MENU_EDGE);
        card.setBackground(bg);
        card.setClickable(true);
        return card;
    }

    /** Beside what was touched, and whole on the screen. */
    private void placeMenu(FrameLayout root, FrameLayout layer, LinearLayout card, View anchor, int wide) {
        int[] at = new int[2], base = new int[2];
        anchor.getLocationInWindow(at);
        root.getLocationInWindow(base);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wide, -2);
        lp.leftMargin = Math.min(at[0] - base[0] + Math.min(anchor.getWidth(), Ui.u(120)) + Ui.u(10), root.getWidth() - wide - Ui.u(10));
        card.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int most = root.getHeight() - Ui.u(20), tall = Math.min(card.getMeasuredHeight(), most);
        if (card.getMeasuredHeight() > most) lp.height = most;
        lp.topMargin = Math.max(Ui.u(10), Math.min(at[1] - base[1], root.getHeight() - tall - Ui.u(10)));
        layer.addView(card, lp);
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        // it unfolds from there
        card.setPivotX(0);
        card.setPivotY(Math.max(0, Math.min(tall, at[1] - base[1] + anchor.getHeight() / 2f - lp.topMargin)));
        Motion.pop(card);
    }

    void showMenu(View anchor, String title, String[] items, final MenuPick cb) {
        final FrameLayout root = (FrameLayout) findViewById(android.R.id.content), layer = menuLayer(root);
        LinearLayout card = menuCard();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(0, Ui.u(14), 0, Ui.u(10));
        TextView h = Ui.label(this, title, Ui.TEXT_2);
        h.setPadding(Ui.u(26), Ui.u(4), Ui.u(26), Ui.u(10));
        card.addView(h);
        // the choices scroll under the title when there are more than the screen holds
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        card.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            TextView t = Ui.text(this, Ui.medium, 20, Ui.TEXT);
            t.setText(items[i]);
            t.setPadding(Ui.u(26), Ui.u(16), Ui.u(26), Ui.u(16));
            t.setBackground(Ui.pressable(null, Ui.u(12)));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { root.removeView(layer); menuLayer = null; cb.pick(which); }
            });
            list.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        placeMenu(root, layer, card, anchor, Ui.u(320));
    }

    // ------------------------------------------------------------------ hidden apps & settings

    List<String> hidden() {
        List<String> keys = new ArrayList<>();
        String saved = prefs.getString("hidden", null);
        if (saved == null) {
            // First run: hide the vendor's duplicate theme/skin apps and test tools.
            for (App a : apps) {
                String l = a.label.toLowerCase(Locale.ROOT);
                if (l.equals("theme") || l.equals("skin change") || a.label.contains("测试")) keys.add(a.key());
            }
            if (!apps.isEmpty()) saveHidden(keys);
            return keys;
        }
        for (String k : saved.split("\n")) if (k.length() > 0) keys.add(k);
        return keys;
    }

    void saveHidden(List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append('\n');
        prefs.edit().putString("hidden", sb.toString()).apply();
    }

    void refreshShown() {
        List<String> h = hidden();
        shown.clear();
        for (App a : apps) if (!h.contains(a.key())) shown.add(a);
        drawerAdapter.notifyDataSetChanged();
        if (settings != null && settings.getVisibility() == View.VISIBLE) fillSettings();
    }

    void appMenu(View anchor, final App a) {
        final boolean pinned = dockKeys().contains(a.key());
        showMenu(anchor, a.label, new String[] { pinned ? "Retirer du dock" : "Ajouter au dock", "Masquer", "Infos sur l'appli" },
                new MenuPick() {
                    @Override public void pick(int which) {
                        if (which == 0) togglePin(a);
                        else if (which == 1) {
                            List<String> h = hidden();
                            h.add(a.key());
                            saveHidden(h);
                            refreshShown();
                        renderTiles();
                            toast(a.label + " masqué (Réglages pour le réafficher)");
                        } else launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", a.cn.getPackageName(), null)));
                    }
                });
    }

    View buildSettings() {
        settings = new FrameLayout(this);
        Ui.page(settings);
        settings.setVisibility(View.GONE);
        settings.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(26), Ui.u(40), 0);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, Ui.light, 40, Ui.TEXT);
        title.setText("Réglages");
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        settingsTitle = title;
        TextView back = Ui.text(this, Ui.medium, 18, Ui.TEXT);
        back.setText("‹ Retour");
        back.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        back.setPadding(Ui.u(26), Ui.u(12), Ui.u(26), Ui.u(12));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPage(null); }
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.rightMargin = Ui.u(12);
        head.addView(back, bl);
        settingsBack = back;
        TextView close = Ui.text(this, Ui.medium, 18, Ui.TEXT);
        close.setText("Fermer");
        close.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        close.setPadding(Ui.u(26), Ui.u(12), Ui.u(26), Ui.u(12));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(false); }
        });
        head.addView(close);
        col.addView(head);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        // what scrolls away fades under the buttons above
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(Ui.u(28));
        settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        settingsBody.setPadding(0, Ui.u(10), 0, Ui.u(40));
        sv.addView(settingsBody);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, 0, 1f);
        under.topMargin = Ui.u(8);
        col.addView(sv, under);
        settings.addView(col, new FrameLayout.LayoutParams(-1, -1));
        if (settings.getVisibility() == View.VISIBLE) fillSettings();
        return settings;
    }

    void showSettings(boolean show) {
        if (settings == null) return;
        if (show) {
            if (settings.getVisibility() != View.VISIBLE && !"*".equals(settingsPage)) settingsPage = null;
            fillSettings(); settings.setVisibility(View.VISIBLE);
        }
        else settings.setVisibility(View.GONE);
    }

    interface Choice { void choose(int which); }

    /** One settings line: a label on the left, pill choices on the right (selected one filled). */
    void choiceRow(String label, String[] options, int selected, final Choice cb) {
        if (skip) return;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.u(16), 0, Ui.u(16));
        TextView l = Ui.text(this, Ui.regular, 21, Ui.TEXT);
        l.setSingleLine(false);
        l.setMaxLines(2);
        l.setText(label);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        boolean rail = Ui.theme.rail && selected >= 0 && options.length > 1;
        if (rail) row.addView(rail(options, selected, cb), new LinearLayout.LayoutParams(-2, -2));
        else for (int i = 0; i < options.length; i++) {
            final int which = i;
            boolean on = i == selected;
            TextView o = Ui.text(this, Ui.medium, 18, on ? (Ui.ON_ACCENT) : Ui.TEXT_2);
            o.setText(options[i]);
            o.setBackground(on ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
            o.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
            o.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { cb.choose(which); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = Ui.u(12);
            row.addView(o, lp);
        }
        settingsBody.addView(row);
        View sep = new View(this);
        sep.setBackgroundColor(Ui.CARD_EDGE);
        settingsBody.addView(sep, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.u(1))));
    }

    private View rail(String[] options, final int selected, final Choice cb) {
        final Segments[] s = new Segments[1];
        s[0] = new Segments(this, options, selected, 18, Ui.u(20), Ui.u(10), new Segments.Pick() {
            @Override public void pick(final int which) {
                s[0].select(which, new Runnable() { @Override public void run() {
                    cb.choose(which);
                    // a choice that only did something ("Voir") leaves the settings as they were: so does the marker
                    s[0].postDelayed(new Runnable() { @Override public void run() { if (s[0].isAttachedToWindow()) s[0].select(selected, null); } }, 700);
                } });
            } });
        return s[0];
    }

    /** A choice about the look of the theme in use, kept as a number. */
    private void lookRow(String label, String[] options, final String setting, int selected) {
        choiceRow(label, options, selected, new Choice() {
            @Override public void choose(int w) { prefs.edit().putInt(Ui.theme.key(setting), w).commit(); recreate(); } });
    }

    /** A setting between 0 and 100 %, seen at once; then: once the finger has left it. */
    private void slideRow(String label, int percent, final Backlight.Bar.Slid to, Runnable then) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.u(6), 0, Ui.u(6));
        TextView l = Ui.text(this, Ui.regular, 21, Ui.TEXT);
        l.setText(label);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView figure = Ui.text(this, Ui.medium, 19, Ui.TEXT_2);
        figure.setGravity(Gravity.END);
        figure.setText(percent + " %");
        Backlight.Bar bar = new Backlight.Bar(this, new Backlight.Bar.Slid() { @Override public void to(int v) { figure.setText(v + " %"); to.to(v); } });
        bar.least = 0;
        bar.left = then;
        bar.show(percent);
        bar.setContentDescription(label);
        row.addView(bar, new LinearLayout.LayoutParams(Ui.u(460), Ui.u(60)));
        row.addView(figure, new LinearLayout.LayoutParams(Ui.u(84), -2));
        settingsBody.addView(row);
        View sep = new View(this);
        sep.setBackgroundColor(Ui.CARD_EDGE);
        settingsBody.addView(sep, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.u(1))));
    }

    void section(String s) {
        skip = !"*".equals(settingsPage) && !ofPage(settingsPage, s);
        if (skip) {
            // of another page: only its name, for the views added after it
            View v = new View(this);
            v.setTag(s);
            settingsBody.addView(v, new LinearLayout.LayoutParams(-1, 0));
            return;
        }
        TextView t = Ui.label(this, s, Ui.ACCENT);
        t.setTag(s);
        t.setPadding(0, Ui.u(30), 0, Ui.u(4));
        settingsBody.addView(t);
    }

    /** What is being built is not of the page shown: building all of them each time took the unit a second or two for every choice made. */
    boolean skip;

    private static boolean ofPage(String page, String section) {
        for (String[] p : PAGES) if (p[0].equals(page)) return java.util.Arrays.asList(p).subList(1, p.length).contains(section);
        return false;
    }

    int radarPick() { int k = prefs.getInt("radarKmh", 20); return k == 10 ? 0 : k == 20 ? 1 : 2; }

    Ui.Glyph pageEye, tileEye;
    TextView pageDist, tileDist;
    private boolean radarWas;

    /** The camera button on a 3D view (a tap: from above or back), with the nearest distance beside it. */
    View topButton(final Car3DView v, final boolean tile) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView dist = Ui.text(this, Ui.medium, tile ? 18 : 24, Ui.TEXT);
        row.addView(dist);
        Ui.Glyph eye = new Ui.Glyph(this, Ui.Glyph.CAMERA, Ui.TEXT, true);
        eye.setContentDescription("Vue de dessus");
        eye.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { v.topPick = !v.fromAbove(); v.requestRender(); radarUi.run(); }
        });
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(Ui.u(tile ? 52 : 64), Ui.u(tile ? 52 : 64));
        el.leftMargin = Ui.u(10);
        row.addView(eye, el);
        if (tile) { tileEye = eye; tileDist = dist; } else { pageEye = eye; pageDist = dist; }
        return row;
    }

    /** What the parking sensors change around the 3D views; looks again by itself while they talk. */
    final Runnable radarUi = new Runnable() { @Override public void run() {
        ui.removeCallbacks(this);
        long now = SystemClock.elapsedRealtime();
        boolean on = Radar.shown(Scene.speed, now);
        String d = on ? String.format(Locale.FRANCE, "%.1f m", Radar.nearest(now) / 100f) : "";
        if (pageDist != null) pageDist.setText(d);
        if (tileDist != null) tileDist.setText(d);
        if (tileEye != null) tileEye.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on != radarWas) {
            radarWas = on;
            if (!on) {      // over: each view goes back to what it was
                if (car3d != null) car3d.topPick = null;
                if (carTile3d != null) carTile3d.topPick = null;
            }
            if (car3d != null) car3d.requestRender();
            if (carTile3d != null) carTile3d.requestRender();
        }
        if (car3d != null) car3d.watchRadar();
        if (carTile3d != null) carTile3d.watchRadar();
        if (on && !isDestroyed()) ui.postDelayed(this, 300);
    } };

    void options3d() {
        Car3DView.optDrive = prefs.getBoolean("drive3d", true);
        Car3DView.optSky = prefs.getBoolean("sky3d", true);
        Car3DView.optCamera = prefs.getBoolean("camera3d", true);
        Car3DView.optSmooth = prefs.getBoolean("smooth3d", true);
        Radar.limit = prefs.getInt("radarKmh", 20);
        Radar.autoTop = prefs.getBoolean("radarTop", false);
        Radar.obstacle = prefs.getBoolean("radarPost", true);
        if (car3d != null) car3d.sceneChanged();
        if (carTile3d != null) carTile3d.sceneChanged();
    }

    void setPref(String key, boolean v) { prefs.edit().putBoolean(key, v).commit(); recreate(); }

    /** Text shown on the 3D car's plates; stays in this app's own settings. */
    void editPlate(final boolean dept) {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setSingleLine(true);
        e.setText(dept ? Plate.dept(this) : Plate.text(this));
        e.setSelectAllOnFocus(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        track(new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(dept ? "Département (vide pour aucun)" : "Plaque d'immatriculation")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String t = Plate.tidy(e.getText().toString());
                        if (dept) prefs.edit().putString("plateDept", t.length() > 3 ? t.substring(0, 3) : t).apply();
                        else if (t.length() > 0) prefs.edit().putString("plate", t).apply();
                        Car3DView.plateRev++;
                        if (car3d != null) car3d.requestRender();
                        if (carTile3d != null) carTile3d.requestRender();
                        fillSettings();
                        applyBars();
                    }
                }).show());
    }

    /** The number on the panels of Endurance: three figures at most. */
    private void raceNumber(final Theme look) {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(3) });
        e.setText(look.number);
        e.setSelectAllOnFocus(true);
        track(new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Numéro de course")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        prefs.edit().putString(look.key("number"), e.getText().toString().trim()).commit();
                        recreate();
                    }
                }).show());
    }

    void fillSettings() {
        settingsBody.removeAllViews();
        section("Apparence");
        if (!skip) settingsBody.addView(ThemePicker.build(this));
        final Theme look = Ui.theme;
        String[] modes = { "dark", "light", "sun", "lights", "sensor" };
        int cur = java.util.Arrays.asList(modes).indexOf(prefs.getString("theme", "dark"));
        choiceRow("Clair ou sombre", new String[] { "Sombre", "Clair", "Soleil", "Phares", "Capteur" }, Math.max(0, cur),
                new Choice() { @Override public void choose(int w) {
                    prefs.edit().putString("theme", new String[] { "dark", "light", "sun", "lights", "sensor" }[w]).commit();
                    recreate(); } });
        long[] st = sunToday();
        TextView th = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);
        th.setSingleLine(false);
        th.setText("Soleil : clair de " + (st == null ? "--" : hm(st[0])) + " à " + (st == null ? "--" : hm(st[1]))
                + " (position de la météo).   Phares : sombre dès que les feux sont allumés"
                + " (actuellement " + (headlightOn ? "allumés" : "éteints") + ").");
        th.setPadding(0, 0, 0, Ui.u(10));
        settingsBody.addView(th);
        section("Couleurs");
        int toned = look.tone.key.startsWith(Tone.FREE) ? Tone.NAMES.length - 1 : Math.max(0, java.util.Arrays.asList(Tone.KEYS).indexOf(look.tone.key));
        choiceRow("Teinte du thème", Tone.NAMES, toned, new Choice() { @Override public void choose(int w) {
            if (w < Tone.KEYS.length) { prefs.edit().putString(look.key("tone"), Tone.KEYS[w]).commit(); recreate(); return; }
            Tone k = look.tone;
            float[] parts = Tone.parts(look.palette(Ui.isLight).accent);
            ColourPicker.open(MainActivity.this, look, true, new float[] { k.none || k.grey ? parts[0] : k.hue, k.none ? 0.5f : k.force, k.lift }, new ColourPicker.Done() {
                @Override public void done(String key) { prefs.edit().putString(look.key("tone"), key).commit(); recreate(); } });
        } });
        final String accent = look.accent(prefs);
        choiceRow("Couleur d'accent", look.accentNames(), accent.startsWith(Tone.FREE) ? look.accents().length - 1 : Math.max(0, java.util.Arrays.asList(look.accents()).indexOf(accent)),
                new Choice() { @Override public void choose(int w) {
                    if (w < look.accents().length - 1) { prefs.edit().putString(look.key("accent"), look.accents()[w]).commit(); recreate(); return; }
                    ColourPicker.open(MainActivity.this, look, false, accent.startsWith(Tone.FREE) ? Tone.numbers(accent) : Tone.parts(Ui.ACCENT), new ColourPicker.Done() {
                        @Override public void done(String key) { prefs.edit().putString(look.key("accent"), key).commit(); recreate(); } });
                } });
        section("Textes");
        if (!skip) {
            settingsBody.addView(FontPicker.build(this, true));
            settingsBody.addView(FontPicker.build(this, false));
        }
        lookRow("Taille des textes", Theme.SIZES, "size", prefs.getInt(look.key("size"), 1));
        lookRow("Petits titres", new String[] { "Minuscules", "Capitales" }, "caps", look.labelCaps() ? 1 : 0);
        section("Cartes et boutons");
        choiceRow("Cartes des widgets", new String[] { "Contour", "Pleines", "Sans" }, Ui.cardStyle,
                new Choice() { @Override public void choose(int w) { prefs.edit().putInt(look.key("cardStyle"), w).commit(); recreate(); } });
        choiceRow("Coins", new String[] { "Droits", "Ronds", "Très ronds" }, Ui.corners,
                new Choice() { @Override public void choose(int w) { prefs.edit().putInt(look.key("corners"), w).commit(); recreate(); } });
        if (look == Theme.ENDURANCE) choiceRow("Numéro de course", new String[] { look.number.length() > 0 ? look.number : "Choisir", "Sans" }, look.number.length() > 0 ? 0 : 1, new Choice() {
            @Override public void choose(int w) {
                if (w == 1) { prefs.edit().putString(look.key("number"), "").commit(); recreate(); }
                else raceNumber(look);
            } });
        lookRow("Contours", Theme.STROKES, "stroke", prefs.getInt(look.key("stroke"), 1));
        if (Ui.wallpaper) lookRow("Transparence des cartes", Theme.VEILS, "veil", prefs.getInt(look.key("veil"), 1));
        final int[] gaps = { 8, 18, 30 };
        choiceRow("Espace entre les widgets", new String[] { "Serré", "Normal", "Large" }, Ui.gap == 8 ? 0 : Ui.gap == 30 ? 2 : 1,
                new Choice() { @Override public void choose(int w) { prefs.edit().putInt(look.key("gap"), gaps[w]).commit(); recreate(); } });
        lookRow("Boutons", Theme.BUTTONS, "buttons", look.buttons());
        int trace = 0;
        for (int i = 0; i < Theme.TRACE_OF.length; i++) if (Theme.TRACE_OF[i] == look.trace()) trace = i;
        if (!skip) settingsBody.addView(TracePicker.build(this, trace));
        lookRow("Horloge et compteurs", new String[] { "Chiffres", "Aiguilles" }, "dials", look.dials() ? 1 : 0);
        lookRow("Bouton de lecture", Theme.PLAYS, "play", look.play());
        lookRow("Icônes du dock", Theme.ICONS, "icons", look.icons());
        section("Fond et animations");
        choiceRow("Fond de l'accueil", Backdrop.NAMES, Ui.backdrop, new Choice() {
            @Override public void choose(int w) { prefs.edit().putInt(look.key("backdrop"), w).commit(); recreate(); } });
        if (Ui.wallpaper) {
            if (!skip) settingsBody.addView(GroundPicker.build(this));
            choiceRow("Couleurs du fond", Backdrop.COLOURS, prefs.getInt(look.key("backdropTint"), look.tint()), new Choice() {
                @Override public void choose(int w) { prefs.edit().putInt(look.key("backdropTint"), w).commit(); recreate(); } });
            Runnable again = new Runnable() { @Override public void run() { fillSettings(); } };
            slideRow("Opacité du fond", Backdrop.keep, new Backlight.Bar.Slid() { @Override public void to(int v) {
                Backdrop.keep = v; prefs.edit().putInt(look.key("groundKeep"), v).apply(); Backdrop.veiled(); } }, again);
            if (Backdrop.blurs()) slideRow("Flou du fond", Backdrop.blur, new Backlight.Bar.Slid() { @Override public void to(int v) {
                Backdrop.blur = v; prefs.edit().putInt(look.key("groundBlur"), v).apply(); Backdrop.veiled(); } }, again);
            choiceRow("Fluidité du fond", Living.LEVELS, Living.level(prefs), new Choice() {
                @Override public void choose(int w) { Living.level(prefs, w); recreate(); } });
            if (Living.on() && Ui.backdrop == Backdrop.MOVING) {
                choiceRow("Onde au toucher", new String[] { "Oui", "Non" }, prefs.getBoolean("groundTouch", false) ? 0 : 1, new Choice() {
                    @Override public void choose(int w) { prefs.edit().putBoolean("groundTouch", w == 0).apply(); fillSettings(); } });
                if (!Backdrop.sounds(Ui.scenery) && Ui.scenery != Backdrop.DIAL && Ui.scenery != Backdrop.ORBIT) choiceRow(Ui.scenery == Backdrop.CELLS ? "Alvéoles selon le moteur" : Ui.scenery == Backdrop.TACHO ? "Aiguilles du fond selon la voiture" : Ui.scenery == Backdrop.BOOST ? "Fond selon le turbo" : Ui.scenery == Backdrop.FLOW ? "Fond selon l'accélération" : "Fond selon la vitesse", new String[] { "Oui", "Non" }, prefs.getBoolean("groundSpeed", true) ? 0 : 1, new Choice() {
                    @Override public void choose(int w) { prefs.edit().putBoolean("groundSpeed", w == 0).apply(); fillSettings(); } });
            }
            if (Ui.scenery == Backdrop.HEAVEN) {
                choiceRow("Temps affiché", Heaven.SKIES, prefs.getInt("skyShown", 0), new Choice() {
                    @Override public void choose(int w) { prefs.edit().putInt("skyShown", w).commit(); recreate(); } });
                choiceRow("Heure du ciel", Heaven.HOURS, prefs.getInt("skyHour", 0), new Choice() {
                    @Override public void choose(int w) { prefs.edit().putInt("skyHour", w).commit(); recreate(); } });
                if (look.lens && Living.on()) choiceRow("Gouttes et givre sur le verre", new String[] { "Oui", "Non" }, prefs.getBoolean("skyGlass", true) ? 0 : 1, new Choice() {
                    @Override public void choose(int w) { prefs.edit().putBoolean("skyGlass", w == 0).commit(); recreate(); } });
            }
            if (look.lens && Living.on()) {
                lookRow("Flou du verre", Theme.BLURS, "glassBlur", prefs.getInt(look.key("glassBlur"), look.blur));
                lookRow("Déformation du verre", Theme.BENDS, "glassBend", prefs.getInt(look.key("glassBend"), 2));
            }
        }
        choiceRow("Météo", Vista.LOOKS, Ui.weatherLook, new Choice() {
            @Override public void choose(int w) { prefs.edit().putInt(look.key("weatherLook"), w).commit(); recreate(); } });
        choiceRow("Animations", Motion.NAMES, Motion.level, new Choice() {
            @Override public void choose(int w) { prefs.edit().putInt(look.key("motion"), w).commit(); recreate(); } });
        if (Motion.on()) {
            choiceRow("Style d'animation", Motion.STYLES, Motion.style, new Choice() {
                @Override public void choose(int w) { prefs.edit().putInt(look.key("motionStyle"), w).commit(); recreate(); } });
            choiceRow("Au toucher", new String[] { "Simple", "Relief" }, Motion.relief ? 1 : 0, new Choice() {
                @Override public void choose(int w) { prefs.edit().putInt(look.key("touch"), w).commit(); recreate(); } });
        }
        choiceRow("Animation au démarrage", new String[] { "Oui", "Non", "Voir" }, prefs.getBoolean("intro", true) ? 0 : 1,
                new Choice() { @Override public void choose(int w) {
                    if (w == 2) { Intro.shown = false; boolean on = prefs.getBoolean("intro", true); prefs.edit().putBoolean("intro", true).commit();
                        Intro.show(MainActivity.this); prefs.edit().putBoolean("intro", on).commit(); return; }
                    prefs.edit().putBoolean("intro", w == 0).apply(); fillSettings(); } });
        if (look.customised(prefs)) choiceRow("Réglages de ce thème", new String[] { "Remettre d'origine" }, -1,
                new Choice() { @Override public void choose(int w) { look.reset(prefs); recreate(); } });
        OverVolume.settings(this);
        section("Affichage");
        choiceRow("Barre d'état", new String[] { "Masquée (swipe)", "Visible" }, prefs.getBoolean("fullscreen", true) ? 0 : 1,
                new Choice() { @Override public void choose(int w) { setPref("fullscreen", w == 0); } });
        choiceRow("Horloge", new String[] { "15:55", "15:55:30" }, prefs.getBoolean("seconds", false) ? 1 : 0,
                new Choice() { @Override public void choose(int w) { setPref("seconds", w == 1); } });
        section("Commandes de la voiture");
        choiceRow("Clignotants, feux, frein, volant (ESP32)", new String[] { "Apprentissage" }, -1, new Choice() {
            @Override public void choose(int w) { learn.show(); } });
        choiceRow("Régime, essence, portes, radar, défauts (ESP32)", new String[] { "Valeurs en direct" }, -1, new Choice() {
            @Override public void choose(int w) { canLive.show(); } });

        section("Voiture");
        boolean named = prefs.contains("carName");
        choiceRow("Nom de la voiture", named ? new String[] { carName().isEmpty() ? "Aucun" : carName(), "D'origine" } : new String[] { carName() }, -1, new Choice() {
            @Override public void choose(int w) { if (w == 0) editCarName(); else nameCar(null); } });
        choiceRow("Plaque d'immatriculation", new String[] { Plate.text(this), "Dép. " + (Plate.dept(this).length() > 0 ? Plate.dept(this) : "aucun") }, -1, new Choice() {
            @Override public void choose(int w) { editPlate(w == 1); } });
        choiceRow("Niveau de carburant", new String[] { "%", "Litres" }, tankLitres() ? 1 : 0, new Choice() {
            @Override public void choose(int w) { setTankLitres(w == 1); fillSettings(); }
        });
        choiceRow("Volume selon la vitesse", SPEED_VOL_NAMES, prefs.getInt("speedVol", 0), new Choice() {
            @Override public void choose(int w) {
                prefs.edit().putInt("speedVol", w).apply();
                speedVolLevel = -1;
                if (w == 0) setSpeedVolume(0); else speedVolume();
                fillSettings();
            } });
        TextView sv = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);
        sv.setSingleLine(false);
        sv.setText("Monte le son de la musique et de la radio avec la vitesse (Léger : +1 à 70 et 110 km/h ; Moyen : 50, 80, 110 ; "
                + "Fort : 40, 70, 100, 130). Ton réglage de volume ne change pas. Niveau ajouté maintenant : +"
                + Math.max(0, speedVolLevel) + ".");
        sv.setPadding(0, 0, 0, Ui.u(10));
        settingsBody.addView(sv);
        choiceRow("Boîtier OBD Bluetooth (vitesse, régime, eau)", new String[] { "Oui", "Non" }, prefs.getBoolean("obd", true) ? 0 : 1,
                new Choice() { @Override public void choose(int w) {
                    prefs.edit().putBoolean("obd", w == 0).apply();
                    if (w == 0) {
                        if (android.os.Build.VERSION.SDK_INT >= 31 && checkSelfPermission(BT_CONNECT) != PackageManager.PERMISSION_GRANTED)
                            requestPermissions(new String[] { BT_CONNECT }, 21);
                        startObd();
                    } else Obd.stop();
                    fillSettings();
                } });
        TextView ob = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);
        ob.setSingleLine(false);
        ob.setText("État : " + Obd.status + ". Appaire d'abord le boîtier dans le Bluetooth Android du poste (code souvent 1234 ou 0000).");
        ob.setPadding(0, 0, 0, Ui.u(10));
        settingsBody.addView(ob);
        choiceRow(String.format(Locale.FRANCE, "Calibrage conso (estimée) : %+d %%", Math.round((Car.fuelCal - 1) * 100)),
                new String[] { "−5 %", "Remettre", "+5 %" }, -1, new Choice() {
                    @Override public void choose(int w) {
                        Car.fuelCal = w == 1 ? 1f : Math.max(0.5f, Math.min(1.5f, Car.fuelCal + (w == 0 ? -0.05f : 0.05f)));
                        prefs.edit().putFloat("fuelCal", Car.fuelCal).apply();
                        fillSettings();
                    } });
        final org.json.JSONObject told = fills.toCompare();
        if (told != null) choiceRow(String.format(Locale.FRANCE, "Trajet de %.0f km : %.1f L/100 selon Nyx", told.optDouble("km"), told.optDouble("fuel") * 100 / told.optDouble("km")),
                new String[] { "La voiture affiche…" }, -1, new Choice() { @Override public void choose(int w) { fills.compare(told); } });
        TextView fc = Ui.text(this, Ui.regular, 16, Ui.TEXT_2);
        fc.setSingleLine(false);
        fc.setText("La voiture ne donne pas son débit de carburant : Nyx l'estime d'après la vitesse et le régime. Le vent et les côtes lui échappent.");
        fc.setPadding(0, 0, 0, Ui.u(10));
        settingsBody.addView(fc);
        choiceRow("Données CAN", new String[] { carSharing ? "Partage actif" : "Pas d'accès" }, carSharing ? 0 : -1,
                new Choice() { @Override public void choose(int w) { showSettings(false); showCar(true); } });

        section("Voiture 3D");
        if (Ui.wallpaper || Ui.theme != Theme.NYX) choiceRow("3D : fond", new String[] { "Comme les cartes", "Plein" }, Ui.clear3d ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("clear3d", w == 0).commit(); recreate(); } });
        choiceRow("3D : roues et route animées", new String[] { "Oui", "Non" }, prefs.getBoolean("drive3d", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("drive3d", w == 0).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : caméra automatique (portes, coffre, capot, radars)", new String[] { "Oui", "Non" }, prefs.getBoolean("camera3d", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("camera3d", w == 0).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : accueil au contact", new String[] { "Oui", "Non" }, prefs.getBoolean("hello3d", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("hello3d", w == 0).apply(); fillSettings(); } });
        choiceRow("3D : pluie, neige et essuie-glaces animés", new String[] { "Oui", "Non" }, prefs.getBoolean("sky3d", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("sky3d", w == 0).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : radars de stationnement", new String[] { "Sous 10 km/h", "Sous 20 km/h", "Non" }, radarPick(), new Choice() {
            @Override public void choose(int w) { prefs.edit().putInt("radarKmh", w == 0 ? 10 : w == 1 ? 20 : 0).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : vue pendant les radars", new String[] { "Au bouton", "De dessus" }, prefs.getBoolean("radarTop", false) ? 1 : 0, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("radarTop", w == 1).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : obstacle et voyant clignotant", new String[] { "Oui", "Non" }, prefs.getBoolean("radarPost", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("radarPost", w == 0).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : sous la pluie", new String[] { "30 images/s", "Image la plus fine" }, prefs.getBoolean("smooth3d", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("smooth3d", w == 0).apply(); options3d(); fillSettings(); } });
        choiceRow("3D : temps et lumière", new String[] { "Météo réelle", "Studio" }, prefs.getBoolean("sceneReal", true) ? 0 : 1, new Choice() {
            @Override public void choose(int w) { prefs.edit().putBoolean("sceneReal", w == 0).apply(); updateScene(); fillSettings(); } });
        choiceRow("Banc d'essai (feux, portes, vitesse, météo sans l'ESP32)", new String[] { "Ouvrir" }, -1, new Choice() {
            @Override public void choose(int w) { showBench(true); } });
        extras.settings();
        dashScreen.settings();

        section("Dock");
        choiceRow("Noms sous les icônes", new String[] { "Oui", "Non" }, prefs.getBoolean("dockLabels", true) ? 0 : 1,
                new Choice() { @Override public void choose(int w) { setPref("dockLabels", w == 0); } });
        choiceRow("Applis du dock", new String[] { "Réinitialiser" }, -1,
                new Choice() { @Override public void choose(int w) {
                    prefs.edit().remove("dock").commit(); renderDock(); toast("Dock réinitialisé"); } });

        section("Système");
        Stall.settings(this);
        choiceRow("Launcher par défaut", new String[] { "Changer" }, -1, new Choice() {
            @Override public void choose(int w) {
                if (!launch(new Intent(Settings.ACTION_HOME_SETTINGS))) launch(new Intent(Settings.ACTION_SETTINGS)); } });
        Stock.settings(this);
        choiceRow("Lecture en cours", new String[] { hasMediaAccess() ? "Autorisée" : "Autoriser" }, hasMediaAccess() ? 0 : -1,
                new Choice() { @Override public void choose(int w) {
                    launch(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } });
        choiceRow("Paramètres Android", new String[] { "Ouvrir" }, -1, new Choice() {
            @Override public void choose(int w) { launch(new Intent(Settings.ACTION_SETTINGS)); } });

        section("Démarrage du poste");
        Demarrage.settings(this);

        section("Applications masquées");
        final List<String> h = hidden();
        int perRow = 8;
        LinearLayout row = null;
        for (int i = 0; i < apps.size() && !skip; i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                settingsBody.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final App a = apps.get(i);
            final boolean isHidden = h.contains(a.key());
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(Ui.u(6), Ui.u(12), Ui.u(6), Ui.u(12));
            item.setBackground(Ui.pressable(null, Ui.u(20)));
            item.setAlpha(isHidden ? 0.28f : 1f);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            item.addView(iv, new LinearLayout.LayoutParams(Ui.u(56), Ui.u(56)));
            TextView t = Ui.text(this, Ui.regular, 14, Ui.TEXT);
            t.setText(a.label);
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Ui.u(8);
            item.addView(t, tl);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    List<String> cur = hidden();
                    if (!cur.remove(a.key())) cur.add(a.key());
                    saveHidden(cur);
                    refreshShown();
                }
            });
            row.addView(item, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        if (row != null) for (int i = apps.size() % perRow; i > 0 && i < perRow; i++)
            row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        skip = false;
        TextView ver = Ui.text(this, Ui.regular, 14, Ui.TEXT_3);
        ver.setText("Nyx " + VERSION);
        ver.setPadding(0, Ui.u(30), 0, 0);
        settingsBody.addView(ver);
        showPage(ver);
    }

    // ---- the settings by category

    /** name, then the sections it holds */
    static final String[][] PAGES = {
            { "Apparence", "Apparence", "Couleurs", "Textes", "Cartes et boutons", "Fond et animations", "Volume et portes", "Affichage" },
            { "Accueil et nuit", "Écrans d'accueil", "Mode nuit" },
            { "CarPlay", "Guidage CarPlay", "LIVI" },
            { "Dashcam", "Dashcam", "Caméra de recul", "Aide à la conduite", "Photos et vidéos" },
            { "Voiture", "Voiture", "Compteur sans musique", "Moteur froid", "Boutons du volant", "Commandes de la voiture", "Capteurs pluie et lumière" },
            { "Voiture 3D", "Voiture 3D" },
            { "iPhone", "Appels et messages" },
            { "Trajets", "Dernier trajet", "Carnet de pleins", "Essais et chrono", "Boussole et altitude" },
            { "Alertes", "Alertes", "Alerte de vitesse" },
            { "Applications", "Dock", "Applications masquées" },
            { "Système", "Système", "Démarrage du poste", "Au démarrage de la voiture", "Sauvegarde" } };
    /** the category shown, null: the list of them; "*": everything at once (tests). Kept when the screen is rebuilt. */
    static String settingsPage;

    /** Everything has been built: only what belongs to the page stays. */
    private void showPage(View version) {
        if (settingsTitle != null) settingsTitle.setText(settingsPage == null || settingsPage.equals("*") ? "Réglages" : settingsPage);
        if (settingsBack != null) settingsBack.setVisibility(settingsPage == null || settingsPage.equals("*") ? View.GONE : View.VISIBLE);
        if ("*".equals(settingsPage)) return;
        String[] page = null;
        for (String[] p : PAGES) if (p[0].equals(settingsPage)) page = p;
        if (page == null) {
            settingsBody.removeAllViews();
            LinearLayout.LayoutParams light = new LinearLayout.LayoutParams(-1, -2);
            light.topMargin = Ui.u(16);
            settingsBody.addView(Backlight.row(this), light);
            LinearLayout row = null;
            for (int i = 0; i < PAGES.length; i++) {
                if (i % 3 == 0) {
                    row = new LinearLayout(this);
                    settingsBody.addView(row, new LinearLayout.LayoutParams(-1, -2));
                }
                row.addView(pageCard(PAGES[i]), pageSlot(i % 3));
            }
            for (int i = PAGES.length; i % 3 != 0; i++) row.addView(new View(this), pageSlot(i % 3));       // the last one is as wide as the others
            settingsBody.addView(version);
            return;
        }
        List<String> sections = java.util.Arrays.asList(page).subList(1, page.length);
        boolean keep = false;
        for (int i = 0; i < settingsBody.getChildCount(); i++) {
            View v = settingsBody.getChildAt(i);
            if (v.getTag() instanceof String) keep = sections.contains(v.getTag());
            if (!keep || v == version) v.setVisibility(View.GONE);
        }
    }

    private LinearLayout.LayoutParams pageSlot(int column) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.u(118), 1f);
        lp.topMargin = Ui.u(16);
        if (column > 0) lp.leftMargin = Ui.u(16);
        return lp;
    }

    private View pageCard(final String[] page) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(24), Ui.u(10), Ui.u(24), Ui.u(10));
        c.setBackground(Ui.card());
        TextView n = Ui.text(this, Ui.medium, 24, Ui.TEXT);
        n.setText(page[0]);
        c.addView(n);
        StringBuilder in = new StringBuilder();
        for (int i = 1; i < page.length; i++) if (!page[i].equals(page[0])) in.append(in.length() > 0 ? " · " : "").append(page[i]);
        if (in.length() > 0) {
            TextView t = Ui.text(this, Ui.regular, 15, Ui.TEXT_2);
            t.setText(in);
            t.setSingleLine(false);
            t.setMaxLines(2);
            c.addView(t);
        }
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPage(page[0]); } });
        return c;
    }

    void openPage(String name) {
        settingsPage = name;
        fillSettings();
        ((ScrollView) settingsBody.getParent()).scrollTo(0, 0);
        Motion.rise(settingsBody);
    }

    void togglePin(App a) {
        List<String> keys = dockKeys();
        if (keys.remove(a.key())) toast(a.label + " retiré du dock");
        else { keys.add(a.key()); toast(a.label + " ajouté au dock"); }
        saveDock(keys);
    }

    void open(App a) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(a.cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (launch(i)) showDrawer(false);
    }

    float touchX = -1, touchY = -1;
    private boolean swiping;

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        night.touched();
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) startup.touched();
        homes.touched();
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) Backdrop.touch(e.getX(), e.getY());
        boolean was = swiping;
        swiping = homes.touch(e);
        if (swiping) {
            if (!was) {
                android.view.MotionEvent cancel = android.view.MotionEvent.obtain(e);
                cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            return true;
        }
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) { touchX = e.getRawX(); touchY = e.getRawY(); }
        return super.dispatchTouchEvent(e);
    }

    boolean launch(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Bundle opts = null;
            if (touchX >= 0) {
                // the app grows from where it was touched (same feel as stock Android)
                opts = android.app.ActivityOptions.makeScaleUpAnimation(getWindow().getDecorView(),
                        (int) touchX, (int) touchY, 0, 0).toBundle();
            }
            startActivity(i, opts);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    void toast(String s) { if (resumed) Over.say(this, s); else Toast.makeText(getApplicationContext(), s, Toast.LENGTH_SHORT).show(); }

    final class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int p) { return shown.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public View getView(int p, View v, ViewGroup parent) {
            ImageView iv;
            TextView t;
            if (v == null) {
                LinearLayout item = new LinearLayout(MainActivity.this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER_HORIZONTAL);
                item.setPadding(Ui.u(6), Ui.u(14), Ui.u(6), Ui.u(12));
                item.setBackground(Ui.pressable(null, Ui.u(20)));
                iv = new ImageView(MainActivity.this);
                item.addView(iv, new LinearLayout.LayoutParams(Ui.u(72), Ui.u(72)));
                t = Ui.text(MainActivity.this, Ui.regular, 16, Ui.TEXT);
                t.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
                tl.topMargin = Ui.u(10);
                item.addView(t, tl);
                v = item;
            }
            LinearLayout item = (LinearLayout) v;
            iv = (ImageView) item.getChildAt(0);
            t = (TextView) item.getChildAt(1);
            App a = shown.get(p);
            iv.setImageDrawable(a.icon);
            t.setText(a.label);
            return v;
        }
    }

    // ------------------------------------------------------------------ media

    ComponentName listener() { return new ComponentName(this, MediaListener.class); }

    boolean hasMediaAccess() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(listener().flattenToString());
    }

    final MediaSessionManager.OnActiveSessionsChangedListener sessions =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override public void onActiveSessionsChanged(List<MediaController> list) { pickController(list); }
            };

    final MediaController.Callback mediaCb = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { renderMedia(); }
        @Override public void onMetadataChanged(MediaMetadata m) { renderMedia(); }
        @Override public void onSessionDestroyed() { bindMedia(); }
    };

    boolean sessionsBound;

    void bindMedia() {
        if (!hasMediaAccess()) { setController(null); return; }
        try {
            if (!sessionsBound) {
                msm.addOnActiveSessionsChangedListener(sessions, listener(), ui);
                sessionsBound = true;
            }
            pickController(msm.getActiveSessions(listener()));
        } catch (SecurityException e) {
            setController(null);
        }
    }

    void unbindMedia() {
        if (sessionsBound) { msm.removeOnActiveSessionsChangedListener(sessions); sessionsBound = false; }
        setController(null);
    }

    void pickController(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController m : list) {
                PlaybackState s = m.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) { best = m; break; }
            }
            if (best == null && !list.isEmpty()) best = list.get(0);
        }
        setController(best);
    }

    void setController(MediaController m) {
        if (controller != null) controller.unregisterCallback(mediaCb);
        if (controller != null && (m == null || !m.getSessionToken().equals(controller.getSessionToken()))) track.gone(SystemClock.elapsedRealtime());
        controller = m;
        if (controller != null) controller.registerCallback(mediaCb, ui);
        renderMedia();
    }

    String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    void renderMedia() {
        if (mediaTitle == null && !Ui.wallpaper) return;
        MediaMetadata md = controller == null ? null : controller.getMetadata();
        coverNow = cover(md);
        if (Ui.theme.icons() == Theme.FLAT) {
            // the buttons of the dock go with the picture behind
            int c = prefs.getInt(Ui.theme.key("backdropTint"), Ui.theme.tint()) == Backdrop.COVER ? coverTint() : 0;
            for (Ui.Glyph g : dockIcons) g.disc(c == 0 ? 0 : Landscape.mix(Ui.CARD_TINT, c, Ui.isLight ? 0.30f : 0.42f));
        }
        if (mediaTitle == null) return;
        String title = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
        if (title == null && md != null) title = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);

        if (controller == null || title == null || title.isEmpty()) {
            art.setImageDrawable(null);
            tintMedia(null);
            artPlaceholder.setVisibility(View.VISIBLE);
            mediaControls.setVisibility(controller == null ? View.INVISIBLE : View.VISIBLE);
            mediaProgressRow.setVisibility(View.INVISIBLE);
            mediaAlbum.setText("");
            mediaAction.setVisibility(View.VISIBLE);
            mediaArtist.setMaxLines(2);
            mediaSource.setText(controller == null ? "En lecture" : appLabel(controller.getPackageName()));
            if (!hasMediaAccess()) {
                mediaTitle.setText("Lecture en cours");
                mediaArtist.setText("Autoriser Nyx à lire la musique en cours");
                mediaAction.setText("Autoriser");
                mediaAction.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!launch(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")))
                            launch(new Intent(Settings.ACTION_SETTINGS));
                    }
                });
            } else {
                mediaTitle.setText("Rien en lecture");
                mediaArtist.setText("Lancer CarPlay ou la radio");
                final App livi = findPackage(LIVI);
                mediaAction.setVisibility(livi == null ? View.GONE : View.VISIBLE);
                mediaAction.setText("Ouvrir CarPlay");
                mediaAction.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { if (livi != null) open(livi); }
                });
            }
            updatePlayGlyph();
            return;
        }

        mediaAction.setVisibility(View.GONE);
        mediaControls.setVisibility(View.VISIBLE);
        mediaSource.setText(appLabel(controller.getPackageName()));
        mediaTitle.setText(title);
        String artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null) artist = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        mediaArtist.setMaxLines(1);
        mediaArtist.setText(artist == null ? "" : artist);
        String album = md.getString(MediaMetadata.METADATA_KEY_ALBUM);
        mediaAlbum.setText(album == null ? "" : album);

        Bitmap bmp = coverNow;
        art.setImageBitmap(bmp);
        tintMedia(bmp);
        if (Motion.on() && !title.equals(titleShown)) {
            // the new title slides in with its cover
            for (View v : new View[] { mediaTitle, mediaArtist, mediaAlbum, art }) {
                v.setAlpha(0);
                v.setTranslationX(v == art ? 0 : Ui.u(18));
                v.animate().alpha(1).translationX(0).setDuration(Motion.time(360)).setInterpolator(Motion.EASE).start();
            }
        }
        titleShown = title;
        artPlaceholder.setVisibility(bmp == null ? View.VISIBLE : View.GONE);
        updatePlayGlyph();
        if (skipFrom != null) dimForSkip();
        updateProgress();
    }

    private String titleShown;

    boolean playing() {
        PlaybackState s = controller == null ? null : controller.getPlaybackState();
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    // CarPlay answers a command 2-3 s later: show the expected result at once, keep it until the
    // real state agrees or 5 s pass.
    Boolean wantPlaying;
    long wantUntil, skipUntil;
    String skipFrom;

    void updatePlayGlyph() {
        if (playBtn == null) return;
        boolean real = playing();
        if (wantPlaying != null && (real == wantPlaying || SystemClock.uptimeMillis() > wantUntil)) wantPlaying = null;
        playBtn.setKind((wantPlaying != null ? wantPlaying : real) ? Ui.Glyph.PAUSE : Ui.Glyph.PLAY);
    }

    void togglePlay() {
        if (controller == null) return;
        boolean now = wantPlaying != null ? wantPlaying : playing();
        if (now) controller.getTransportControls().pause();
        else controller.getTransportControls().play();
        wantPlaying = !now;
        wantUntil = SystemClock.uptimeMillis() + 5000;
        updatePlayGlyph();
    }

    void skip(boolean next) {
        if (controller == null) return;
        if (next) controller.getTransportControls().skipToNext();
        else controller.getTransportControls().skipToPrevious();
        skipFrom = String.valueOf(mediaTitle.getText());
        skipUntil = SystemClock.uptimeMillis() + 5000;
        dimForSkip();
    }

    /** Fade the track info while waiting for the next title, so the tap feels taken. */
    void dimForSkip() {
        if (mediaTitle == null) { skipFrom = null; return; }
        boolean waiting = skipFrom != null && SystemClock.uptimeMillis() < skipUntil
                && skipFrom.contentEquals(mediaTitle.getText());
        if (!waiting) skipFrom = null;
        float a = waiting ? 0.35f : 1f;
        art.animate().alpha(a).setDuration(150).start();
        mediaTitle.animate().alpha(a).setDuration(150).start();
        mediaArtist.animate().alpha(a).setDuration(150).start();
        mediaAlbum.animate().alpha(a).setDuration(150).start();
    }

    void updateProgress() {
        if (controller == null || mediaProgressRow == null) return;
        MediaMetadata md = controller.getMetadata();
        PlaybackState s = controller.getPlaybackState();
        long dur = md == null ? 0 : md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if (s != null && dur > 0 && LIVI.equals(controller.getPackageName())) {
            long at = livi.at(md.getString(MediaMetadata.METADATA_KEY_TITLE));
            // the next track is already named by the one and not yet by the other: a moment without
            if (at < 0) mediaProgressRow.setVisibility(View.INVISIBLE);
            else showProgress(at, dur, md, s.getState() == PlaybackState.STATE_PLAYING);
            return;
        }
        if (s == null || dur <= 0 || s.getPosition() < 0) { mediaProgressRow.setVisibility(View.INVISIBLE); return; }
        int st = s.getState();
        long now = SystemClock.elapsedRealtime();
        if (st == PlaybackState.STATE_NONE || st == PlaybackState.STATE_STOPPED || st == PlaybackState.STATE_ERROR || st == PlaybackState.STATE_CONNECTING) track.cut(now);
        String key = md.getString(MediaMetadata.METADATA_KEY_TITLE) + "\n" + md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        float sp = s.getPlaybackSpeed() > 0 ? s.getPlaybackSpeed() : 1f;
        long pos = track.update(key, st == PlaybackState.STATE_PLAYING, s.getPosition(), s.getLastPositionUpdateTime(), sp, stampAge(s, dur), now);
        // well past the end: the player's figure belongs to something else, nothing is better than "2:29 / 2:29"
        if (pos > dur + 3000) { mediaProgressRow.setVisibility(View.INVISIBLE); return; }
        showProgress(pos, dur, md, st == PlaybackState.STATE_PLAYING);
    }

    private void showProgress(long pos, long dur, MediaMetadata md, boolean plays) {
        pos = Math.max(0, Math.min(dur, pos));
        mediaProgressRow.setVisibility(View.VISIBLE);
        mediaProgress.set(pos / (float) dur);
        if (mediaWave != null) mediaWave.set(pos / (float) dur, md.getString(MediaMetadata.METADATA_KEY_TITLE), plays);
        mediaElapsed.setText(DateUtils.formatElapsedTime(pos / 1000));
        mediaDuration.setText(DateUtils.formatElapsedTime(dur / 1000));
    }

    /** Position of the track, kept through the power cut of an engine start. */
    final Track track = new Track();

    /** Age of the position the player gives. Some players (LIVI) stamp it with another time base: -1 when it makes no sense. */
    static long stampAge(PlaybackState s, long dur) {
        long t = s.getLastPositionUpdateTime();
        if (t <= 0) return -1;
        long e = SystemClock.elapsedRealtime() - t, u = SystemClock.uptimeMillis() - t, best = -1;
        for (long d : new long[] { e, u }) if (d >= 0 && d <= dur + 5000 && (best < 0 || d < best)) best = d;
        return best;
    }

    /** Every 5 s while playing, screen shown or not: the position survives a restart of the launcher or of the unit. */
    final Runnable trackSave = new Runnable() {
        @Override public void run() {
            updateProgress();
            startup.note(playing());
            boolean link = "connecté".equals(Obd.status);
            if (link != obdLink) { obdLink = link; track.cut(SystemClock.elapsedRealtime()); }
            if (track.key() != null && track.playing())
                getSharedPreferences("track", 0).edit().putString("key", track.key()).putLong("pos", track.shown(SystemClock.elapsedRealtime()))
                        .putLong("wall", System.currentTimeMillis()).apply();
            ui.postDelayed(this, 5000);
        }
    };
    boolean obdLink;
    long sharedAt;

    void restoreTrack() {
        android.content.SharedPreferences p = getSharedPreferences("track", 0);
        String k = p.getString("key", null);
        long gap = Math.abs(System.currentTimeMillis() - p.getLong("wall", 0));
        if (k != null && gap < 30 * 60_000L) track.restore(k, p.getLong("pos", 0), SystemClock.elapsedRealtime());
        ui.postDelayed(trackSave, 5000);
    }

    void openLivi() {
        App livi = findPackage(LIVI);
        if (livi != null) open(livi); else openMediaApp();
    }

    void openMediaApp() {
        if (controller != null) {
            if (controller.getSessionActivity() != null) {
                try { controller.getSessionActivity().send(); return; } catch (Exception ignored) {}
            }
            App a = findPackage(controller.getPackageName());
            if (a != null) { open(a); return; }
        }
        App livi = findPackage(LIVI);
        if (livi != null) open(livi);
    }

    // ------------------------------------------------------------------ weather

    double[] lastFix() {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (!askedLocation) {
                askedLocation = true;
                requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION }, 1);
            }
            return null;
        }
        Location best = null;
        try {
            for (String p : lm.getAllProviders()) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {}
        return best == null ? null : new double[] { best.getLatitude(), best.getLongitude() };
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 21) { startObd(); return; }
        weatherAt = 0;
        refreshWeather();
    }

    boolean weatherBusy, weatherFailed = true;

    /** At boot the network comes up after the launcher: fetch the weather as soon as it is there. */
    void watchNetwork() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            netCallback = new android.net.ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network n) {
                    ui.postDelayed(new Runnable() {
                        @Override public void run() { if (weatherFailed && !isDestroyed()) { weatherAt = 0; refreshWeather(); } }
                    }, 1500);
                }
            };
            cm.registerNetworkCallback(new android.net.NetworkRequest.Builder()
                    .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), netCallback);
        } catch (Exception ignored) { netCallback = null; }
    }

    android.net.ConnectivityManager.NetworkCallback netCallback;

    void refreshWeather() {
        if (weatherBusy) return;
        weatherBusy = true;
        weatherAt = System.currentTimeMillis();
        final double[] fix = lastFix();
        new Thread(new Runnable() {
            @Override public void run() {
                Weather w = null;
                String city = null;
                try {
                    double lat, lon;
                    if (fix != null) {
                        lat = fix[0]; lon = fix[1];
                        prefs.edit().putFloat("lat", (float) lat).putFloat("lon", (float) lon).apply();
                        city = geocode(lat, lon);
                    } else {
                        Object[] ip = Weather.ipLocation();
                        if (ip != null) {
                            lat = (Double) ip[0]; lon = (Double) ip[1]; city = (String) ip[2];
                            if (!prefs.contains("lat")) prefs.edit().putFloat("lat", (float) lat).putFloat("lon", (float) lon).apply();
                        }
                        else if (prefs.contains("lat")) { lat = prefs.getFloat("lat", 0); lon = prefs.getFloat("lon", 0); }
                        else throw new Exception("no location");
                    }
                    w = Weather.fetch(lat, lon);
                    w.city = city;
                } catch (Exception e) {
                    w = null;
                }
                final Weather fw = w;
                ui.post(new Runnable() {
                    @Override public void run() {
                        weatherBusy = false;
                        if (fw == null && wDesc == null && weatherTile == null) { weatherFailed = true; return; }
                        if (fw == null) {
                            weatherFailed = true;
                            weatherAt = System.currentTimeMillis() - WEATHER_EVERY + 60_000; // retry in a minute
                            if (lastWeather != null) return;   // keep showing the last known weather
                            if (wDesc == null) return;
                            wDesc.setText("Météo indisponible");
                            wRange.setText("");
                            return;
                        }
                        weatherFailed = false;
                        prefs.edit().putString("weatherCache", fw.encode())
                                .putLong("weatherCacheAt", System.currentTimeMillis()).apply();
                        renderWeather(fw);
                    }
                });
            }
        }).start();
    }

    String geocode(double lat, double lon) {
        try {
            if (!android.location.Geocoder.isPresent()) return null;
            List<android.location.Address> r = new android.location.Geocoder(this, Locale.FRANCE).getFromLocation(lat, lon, 1);
            if (r == null || r.isEmpty()) return null;
            android.location.Address a = r.get(0);
            return a.getLocality() != null ? a.getLocality() : a.getSubAdminArea();
        } catch (Exception e) {
            return null;
        }
    }

    Weather lastWeather;

    void renderWeather(Weather w) {
        lastWeather = w;
        if (weatherTile != null) weatherTile.refresh();
        if (weatherScreen.view != null) weatherScreen.view.refresh();
        if (wTemp == null) return;
        wTemp.setText(Math.round(w.temp) + "°");
        wDesc.setText(w.describe());
        if (weatherShort) wRange.setText(String.format(Locale.FRANCE, "%d° / %d°", Math.round(w.min), Math.round(w.max)));
        else wRange.setText(String.format(Locale.FRANCE, "%d° / %d°   ·   vent %d km/h",
                Math.round(w.min), Math.round(w.max), Math.round(w.wind)));
        wCity.setText(w.city == null || w.city.isEmpty() ? "Météo" : w.city);
        wCity.setTextColor(w.icy() ? Ui.ACCENT : Ui.TEXT_2);
        if (w.icy()) wCity.setText(wCity.getText() + "  ·  verglas");
    }
}
