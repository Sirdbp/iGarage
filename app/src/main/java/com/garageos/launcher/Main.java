package com.garageos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class Main extends Activity {
    // ── iGARAGE: partes de Main en archivos aparte (Main.java partido en piezas) ──
    final Aceite aceite = new Aceite(this);
    final Mantenimiento mant = new Mantenimiento(this);
    final TarjetasInicio tarjetas = new TarjetasInicio(this);
    final BarraInferior barra = new BarraInferior(this);
    final AuroraUi auroraUi = new AuroraUi(this);
    final CobaltoUi cobaltoUi = new CobaltoUi(this);
    final FaroUi faroUi = new FaroUi(this);
    final MirageUi mirageUi = new MirageUi(this);
    final CockpitUi cockpitUi = new CockpitUi(this);
    final CardsUi cardsUi = new CardsUi(this);
    final ExportarBt exportarBt = new ExportarBt(this);
    final Personalizacion personalizar = new Personalizacion(this);
    final Copias copias = new Copias(this);
    final Bienvenida bienvenida = new Bienvenida(this);
    final YouTubePanel youtube = new YouTubePanel(this);       // YouTube en el mapa, a pantalla partida o completa
    final Encendido encendido = new Encendido(this);           // cable de energía = encendido del vehículo
    final Somnolencia somnolencia = new Somnolencia(this);     // seguridad vial: sueño del conductor
    final InicioPredeterminado inicioPred = new InicioPredeterminado(this);
    final PantallaCelular celular = new PantallaCelular(this);
    final EscanerObd escaner = new EscanerObd(this);
    final Actualizaciones actualizaciones = new Actualizaciones(this);
    final Cajon cajon = new Cajon(this);
    final CarbonoUi carbonoUi = new CarbonoUi(this);

    static int RED = 0xFF2F7CF6;   // color de acento (configurable)
    static int BG = 0xFF15171C;
    static int CARD = 0xFF1E2128;
    static int INNER = 0xFF262A33;
    static int BTN = 0xFF2A2E37;
    static int DOCK = 0xFF0D0E11;
    static int TEXT = 0xFFF2F3F5;
    static int MUTED = 0xFF8B9099;
    static int SOFT = 0xFFC5C8CE;
    static int CIRCLE = 0xFF23262E;
    static int ICON = 0xFFFFFFFF;
    static boolean LIGHT;
    /** #86: modo del mapa (Ajustes → Mapa y clima → «Modo del mapa»); de fábrica igual que la interfaz. */
    static boolean MAP_LIGHT;
    static int RED_DARK = 0xFF2A1416;

    static final String PKG_HUR = "com.andrerinas.headunitrevived";
    static final String PKG_WEB = "org.bromite.bromite";
    static final String ASSET_HUR = "apps/headunit-revived.apk";

    static final Locale ES = new Locale("es", "CO");

    // ranuras configurables: id, nombre, palabras clave en el nombre de la app, palabras clave en el paquete
    static final String[][] SLOTS = {
        {"radio", "Radio", "radio|fm|收音", "radio|fm"},
        {"bt", "Bluetooth", "bluetooth|bt|teléfono|telefono|phone", "bluetooth|.bt|btphone|btmusic"},
        {"cam", "Cámara", "cámara|camara|camera|avin|reversa|dvr", "avin|camera|dvr|backcar|reverse"},
        {"files", "Archivos", "archivo|explorador|gestor|file|files", "filemanager|fileexplorer|documentsui|file"},
        {"settings", "Ajustes", "", ""},
    };
    static final String[] SLOT_ICONS = {"radio", "bluetooth", "photo_camera", "folder", "settings"};

    SharedPreferences prefs;
    final Handler h = new Handler();
    // El cajón fuerza una lectura nueva. Los demás consumidores comparten la
    // misma lista ordenada desde el primer acceso hasta que cambia un paquete.
    private List<ResolveInfo> catalog;
    final List<ResolveInfo> apps = new java.util.AbstractList<ResolveInfo>() {
        private List<ResolveInfo> current() {
            if (catalog == null) loadApps();
            return catalog;
        }
        public int size() { return current().size(); }
        public ResolveInfo get(int index) { return current().get(index); }
        public java.util.Iterator<ResolveInfo> iterator() { return current().iterator(); }
    };
    private final HashMap<String, Bitmap> iconCache = new HashMap<String, Bitmap>();

    FrameLayout root;
    FrameLayout board;
    FrameLayout drawer;
    float s = 1f;
    private int builtW, builtH;
    /** Ancho extra (en unidades de 1024x600) en pantallas más anchas. */
    float ex;
    // ── diseño del inicio (Bloque 2) ──
    /** Ancho de la barra lateral de botones (modo «Lateral»). */
    static final float RAIL = 96;
    boolean sideDock, compactDock, playerLeft, showCar, showMap, railLeft, dockLabels, showPlayer, carSpeed, oilHome, noDock;
    int dockCount = 7;
    /** Tamaño de la letra (2.19, Tinoyevski #18): multiplica todos los textos. 1 = el de siempre. */
    static float FONT = 1f;
    /** x donde empieza el área de tarjetas (con la barra lateral a la izquierda), alto de las tarjetas y arriba del dock. */
    float ox, cardH = 380, dockTop = 456, boardH = 600;
    /**
     * Diseño vertical (2.21, issue #17): pantallas en retrato tipo Tesla. El lienzo mide 720 de ancho y el alto que
     * tenga la pantalla: arriba el mapa grande, debajo la tarjeta del vehículo y el reproductor, y abajo la barra.
     * En horizontal mapY = rowY = 64 y mapH = cardH, o sea, todo queda como siempre.
     */
    boolean vertical;
    float mapY = 64, mapH = 380, rowY = 64;
    /** Vertical con solo la tarjeta del vehículo: flota sobre una esquina del mapa y los botones del mapa le dejan sitio. */
    float insL, insR;
    View carCard;
    /** Columnas: x de la tarjeta del vehículo, del mapa y del reproductor, y anchos del mapa y del reproductor. */
    float carX = 16, mapX = 328, mapW = 420, audX = 760, audW = 248;
    TextView topSpeedTv, topOilTv;
    Gauge carGauge, mapGauge;
    View mapGaugeBox;   // velocímetro del mapa en una esquina de abajo: baja junto con el panel
    ImageView wifiIc, btIc;
    /** Reproductor vertical (tarjeta alta, p. ej. con la barra lateral): carátula y botones más grandes. */
    boolean tallPlayer;
    /** Escala de 1024x600 para Ajustes, el cajón y sus ventanas: con la barra lateral el inicio se agranda, pero
     *  esas pantallas deben conservar su tamaño (en un S23 con barra lateral Ajustes quedaba cortado arriba). */
    float uiS = 1f;
    static final int[] SIM_W = {0, 1024, 1280, 1920, 2000, 1280, 768, 1080, 768};
    static final int[] SIM_H = {0, 600, 720, 720, 1200, 480, 1024, 1920, 880};   // 8: tipo Tesla con barra de clima (casi cuadrada)

    TextView weatherTv, weatherCityTv;
    ImageView weatherIc;
    LinearLayout weatherBox;
    double wLat = Double.NaN, wLon = Double.NaN;
    /** Última ubicación conocida para calcular el amanecer y el atardecer del tema automático (#33). */
    private double sunLat = Double.NaN, sunLon = Double.NaN;
    long weatherAt;
    Weather.Now weatherNow;
    LinearLayout panelWx, panelWxHours;
    ImageView panelWxIc;
    TextView panelWxTemp, panelWxDesc, panelWxHiLo;
    FrameLayout settingsView;
    int settingsCat = -1;
    TextView timeTv, dateTv, greetTv, speedTv, gpsTv, aaBtnTv, aaSubTv, trackTv, artistTv, carTv, chipTv;
    private NowPlaying nowPlaying;
    Boolean playingState;
    TextView sourceTv, timePosTv, mapTagTv, cpSubTv;
    View mapTagBox, navSearchBtn, navHud, navLaneBox, topNavPill;
    Nav.ManeuverView navTurnIc, topNavIc;
    Nav.LaneStripView navLaneView;
    TextView navDistTv, navStepTv, navEtaTv, speedSignTv, camBadgeTv, topNavDistTv;
    final List<Nav.Place> pendingStops = new ArrayList<Nav.Place>();
    LiveMapView liveMap;
    private MediaWatcher mediaWatcher;
    private Hcn hcn;   // pantallas HCN / Hengchen (issue #5)
    private boolean askedPerms;
    static final int SDK = android.os.Build.VERSION.SDK_INT;
    PlayerArt playerArt;
    // estado de la pista
    String curTitle, curArtist, curSource;
    Bitmap curArt;
    /** Canción cuya carátula de internet ya se pidió (clave de CoverFetch): no se pide dos veces. */
    String coverAsked;
    /**
     * Carátula de internet y su canción. Va aparte de curArt: algunas fuentes (ZLink por MediaSession) mandan «sin
     * carátula» en cada aviso de tiempo o de play/pausa y borrarían la de internet a cada segundo.
     */
    String coverKey;
    Bitmap coverArt;
    long durMs = -1, posBaseMs = 0, posBaseAt = 0;
    // para el diagnóstico del reproductor: de dónde salió el tiempo y el último que mandó Bluetooth
    private String posSrc = "—";
    private long btPosMs = -1, btPosAt;
    boolean posKnown;
    private String curOrigin;
    private BtBridge bt;
    View gpsDot;
    ImageView playIc;

    LocationManager lm;
    long lastFix, lastFixAny, gpsStartAt;
    boolean installing;

    // ───────────────────────── ciclo de vida ─────────────────────────

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Guard.install(this);
        if (Canal.PLAY) Store.init(this);
        Guard.startWatchdog();
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        // Solo al estrenar iGARAGE. La opción automática también deja nav_app sin clave.
        if (!prefs.contains("setup_done") && prefs.getAll().isEmpty()) {
            prefs.edit().putString("nav_app", "internal").apply();
        }
        I18n.init(this, prefs);
        Mirage.init(this, prefs);
        Ix3.init(this);
        Custom.load(prefs);   // iGARAGE: tema propio hecho en iGarage Studio
        customRev = Custom.rev;
        LiveMapView.headingUp = prefs.getBoolean("map_heading", false);
        LiveMapView.carLow = prefs.getInt("map_car_pos", 0) == 1;
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (getPackageName().endsWith(".debug") && getIntent() != null && "saltar".equals(getIntent().getStringExtra("prueba")))
            prefs.edit().putBoolean("setup_done", true).apply();
        migrateOrSetup();
        testHook(getIntent());
        applyTheme();
        applyAccent();
        // escáner OBD-II: si está encendido y elegido, el monitor arranca con iGARAGE (alertas aunque no se mire)
        if (escaner.obdOn() && prefs.contains("obd_addr") && prefs.getBoolean("obd_autostart", true) && !Obd.running()) {
            try { ObdService.start(this); } catch (Throwable ignored) { Guard.soft(ignored); }
        }

        root = new FrameLayout(this) {
            @Override
            protected void onSizeChanged(int w, int hh, int ow, int oh) {
                super.onSizeChanged(w, hh, ow, oh);
                if (w > 0 && hh > 0 && (w != builtW || hh != builtH)) {
                    builtW = w;
                    builtH = hh;
                    sizeStorm(w, hh);
                    final int fw = w, fh = hh;
                    post(new Runnable() { public void run() { build(fw, fh); } });
                }
            }
        };
        root.setBackgroundColor(BG);
        setContentView(root);
        // Versión Play (targetSdk 36): desde Android 15 la ventana va siempre de borde a borde; el inicio no se mete
        // debajo de la barra de navegación (si no se ocultó) ni del recorte de la cámara
        if (Canal.PLAY && SDK >= 35) try { Bars.edgeToEdge(this); } catch (Throwable ignored) { Guard.soft(ignored); }
        seedWeatherLoc();
        if (prefs.contains("sun_lat")) { sunLat = prefs.getFloat("sun_lat", 0); sunLon = prefs.getFloat("sun_lon", 0); }
        if (!Double.isNaN(wLat)) sunSpot(wLat, wLon);
        aceite.startOdo();
        if ("internal".equals(prefs.getString("nav_app", null)) && Nav.restore(this)) LiveMapView.headingUp = true;
        // mapa sin conexión: aviso al terminar la descarga y, si quedó a medias (se apagó el carro), continuarla
        MapDownload.onFinish = new Runnable() { public void run() { personalizar.onMapDownloadFinished(); } };
        if (MapDownload.paused(this) && !prefs.getBoolean("map_dl_user_paused", false)) {
            h.postDelayed(new Runnable() { public void run() { if (!isFinishing()) MapDownload.resume(Main.this); } }, 20000);
        }

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgReceiver, f);
        try {
            getContentResolver().registerContentObserver(
                android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS), false, brightObs);
        } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            getContentResolver().registerContentObserver(android.provider.Settings.System.getUriFor(Fyt.CAR_MODE), false, lightsObs);
        } catch (Throwable ignored) { Guard.soft(ignored); }
        startFyt();
        IntentFilter t = new IntentFilter(Intent.ACTION_TIME_TICK);
        t.addAction(Intent.ACTION_TIME_CHANGED);
        t.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeReceiver, t);
        try {
            registerReceiver(usbReceiver, new IntentFilter("android.hardware.usb.action.USB_DEVICE_ATTACHED"));
        } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            registerReceiver(usbOffReceiver, new IntentFilter("android.hardware.usb.action.USB_DEVICE_DETACHED"));
        } catch (Throwable ignored) { Guard.soft(ignored); }
        nowPlaying = new NowPlaying(this, new NowPlaying.Listener() {
            public void onTrack(NowPlaying.Track t) { showTrack(t); }
        });
        try { nowPlaying.start(); } catch (Throwable ignored) { Guard.soft(ignored); }
        NotifArt.listener = new NotifArt.Listener() {
            public void onAaNotification(final Bitmap art, final java.util.List<String> texts) {
                h.post(new Runnable() { public void run() { applyAaNotif(art, texts); } });
            }
        };
        if (SDK >= 21) {
            try {
                mediaWatcher = new MediaWatcher(this, new NowPlaying.Listener() {
                    public void onTrack(final NowPlaying.Track t) {
                        h.post(new Runnable() { public void run() { showTrack(t); } });
                    }
                });
                // onResume inicia la escucha, también en el primer arranque.
            } catch (Throwable e) { mediaWatcher = null; }
        }
        bt = new BtBridge(this, new BtBridge.Listener() {
            public void onBtState(NowPlaying.Track t) { showTrack(t); }
        });
        try {
            hcn = new Hcn(this, new NowPlaying.Listener() {
                public void onTrack(NowPlaying.Track t) { showTrack(t); }
            });
            hcn.start();   // en cualquier otra pantalla no hace nada
        } catch (Throwable e) { hcn = null; }
        clwBt = BtBridge.available(this);
        prefs.registerOnSharedPreferenceChangeListener(backupWatch);
        try {
            IntentFilter sf = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            sf.addAction(Intent.ACTION_SCREEN_ON);
            registerReceiver(screenReceiver, sf);
        } catch (Throwable ignored) { Guard.soft(ignored); }
        bienvenida.maybeWelcomeAtBoot();
        bienvenida.maybeBootApp();
        encendido.start();
        bt.onPhoneStarted = new Runnable() { public void run() { onPhoneStartedBt(); } };
        bt.onLost = new Runnable() { public void run() { btRouted = false; } };
        h.postDelayed(btTicker, 3000);
        try {
            IntentFilter bf = new IntentFilter("android.bluetooth.device.action.ACL_CONNECTED");
            bf.addAction("android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED");
            registerReceiver(btConnReceiver, bf);
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    // ───────────────────────── audio Bluetooth ─────────────────────────

    boolean clwBt;
    /** true cuando «Audio Bluetooth» fue la última app de fuente al frente (el sistema le dio el sonido). */
    boolean btRouted;
    private long lastBtConnect, lastBtOpen;
    /** Apps de fuente de fábrica: si pasan al frente, el sonido deja de ser Bluetooth. */
    static final String[] OTHER_SOURCES = {"com.clw.fmam", "com.clw.aux", "com.clw.dvd", "com.clw.video",
        "com.autochips.dvdplayer", "com.autochips.ipodplayer", "com.android.music", "com.clw.music", "com.clw.media"};

    /** Pantallas Clinkway: iGARAGE pasa el sonido a Bluetooth cuando el celular empieza a sonar. */
    boolean btAutoOn() {
        return clwBt && prefs.getBoolean("bt_auto3", false);
    }

    private final long startedAt = SystemClock.elapsedRealtime();

    /** Paquete de la app que está al frente (Android 4.x; en versiones nuevas puede venir vacío). */
    String topPackage() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<android.app.ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            if (t != null && !t.isEmpty() && t.get(0).topActivity != null) return t.get(0).topActivity.getPackageName();
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return null;
    }

    /** Sigue qué app de fuente estuvo al frente por última vez. */
    void trackSource() {
        String top = topPackage();
        if (top == null) return;
        if (top.equals(BtBridge.PKG)) btRouted = true;
        else for (String p : OTHER_SOURCES) if (p.equals(top)) { if (btRouted) BtBridge.log("otra fuente al frente: " + top); btRouted = false; }
    }

    /** El celular empezó a sonar por Bluetooth. */
    private void onPhoneStartedBt() {
        if (!btAutoOn()) return;
        if (SystemClock.elapsedRealtime() - startedAt < 60000) { BtBridge.log("no se cambió: iGARAGE acaba de arrancar"); return; }
        String top = topPackage();
        if (top != null && (top.contains("btphone") || top.contains("dialer") || top.contains("incallui"))) { BtBridge.log("no se cambió: llamada en curso"); return; }
        if ("Android Auto".equals(curSource) && aaRunning()) { BtBridge.log("no se cambió: Android Auto tiene el sonido"); return; }
        trackSource();
        if (btRouted) { BtBridge.log("el sonido ya es Bluetooth"); return; }
        openBtAudioApp(false);
    }

    /** Otras pantallas: al conectar el celular, abre un momento la app de música Bluetooth y vuelve. */
    private final BroadcastReceiver btConnReceiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (a != null && a.contains("CONNECTION_STATE_CHANGED")) {
                int st = -1;
                try { st = i.getIntExtra("android.bluetooth.profile.extra.STATE", -1); } catch (Throwable ignored) { Guard.soft(ignored); }
                if (st != 2) return; // 2 = conectado
            }
            BtBridge.log("celular conectado por Bluetooth");
            if (clwBt) { if (bt != null && btAutoOn()) bt.connect(); return; }
            if (!prefs.getBoolean("bt_open_connect", false)) return;
            long now = SystemClock.elapsedRealtime();
            if (now - lastBtConnect < 20000) return;
            lastBtConnect = now;
            h.postDelayed(new Runnable() { public void run() { openBtAudioApp(false); } }, 4000);
        }
    };

    /** App de música Bluetooth de esta pantalla (la elegida o la que se detecta por el nombre). */
    ComponentName btMusicApp() {
        String c = prefs.getString("btaudio", null);
        if (c != null) return ComponentName.unflattenFromString(c);
        ResolveInfo r = find("audio bluetooth|música bluetooth|musica bluetooth|bt music|bluetooth music|música bt|musica bt|a2dp",
                "btmusic|bt.music|bt_music|btaudio|a2dp|bluetoothmusic|music.bt");
        return r == null ? null : new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
    }

    /** Abre la app de música Bluetooth un instante (para que tome el sonido) y regresa a donde estaba el usuario. */
    boolean openBtAudioApp(boolean manual) {
        final String top = topPackage();
        if (!manual) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastBtOpen < 15000) return false;
            if (top != null && (top.contains("backcar") || top.contains("avin") || top.contains("camera") || top.contains("dvr"))) {
                BtBridge.log("no se abrió la app BT: cámara de reversa al frente"); return false;
            }
            if (top == null && !hasWindowFocus()) { BtBridge.log("no se abrió la app BT: no sé qué app está al frente"); return false; }
            if (settingsView != null && hasWindowFocus()) { BtBridge.log("no se abrió la app BT: ajustes abiertos"); return false; }
            lastBtOpen = now;
        }
        // tarea a la que se vuelve después (otra app, por ejemplo Waze), o iGARAGE
        int backTask = -1;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<android.app.ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            if (top != null && !top.equals(getPackageName()) && !top.equals(BtBridge.PKG) && t != null && !t.isEmpty()) backTask = t.get(0).id;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        final int back = backTask;
        ComponentName cn = btMusicApp();
        if (cn == null) {
            if (manual) { toast("Elige primero la app de música Bluetooth"); inicioPred.pickFor("btaudio", "Música Bluetooth"); }
            return false;
        }
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(cn);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            btRouted = true;
            BtBridge.activations++;
            BtBridge.log("abierta " + cn.getPackageName() + " para tomar el sonido" + (back >= 0 ? " (luego vuelve a " + top + ")" : ""));
        } catch (Throwable e) {
            if (manual) toast("No se pudo abrir la app");
            return false;
        }
        h.postDelayed(new Runnable() { public void run() {
            // si el usuario ya cambió de app, no lo movemos
            String now = topPackage();
            BtBridge.log("revisando la vuelta: al frente " + now + (hasWindowFocus() ? " (inicio con foco)" : ""));
            // 2.30 (#47): en Android 5+ el sistema solo deja ver las tareas propias y topPackage() responde iGARAGE aunque
            // la app de música esté al frente; antes eso se leía como «el usuario abrió otra app» y nunca se volvía.
            boolean self = getPackageName().equals(now);
            if (self && hasWindowFocus()) { BtBridge.log("no se volvió: ya estás en el inicio"); return; }
            if (now != null && !(self && SDK >= 21) && !now.equals(BtBridge.PKG) && !now.equals(btMusicApp() != null ? btMusicApp().getPackageName() : "")) {
                BtBridge.log("no se volvió: el usuario abrió " + now); return;
            }
            try {
                if (back >= 0) {
                    ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).moveTaskToFront(back, 0);
                    BtBridge.log("vuelta a " + top);
                    return;
                }
            } catch (Throwable ignored) { Guard.soft(ignored); }
            BtBridge.log("vuelta al inicio");
            // 2.30: primero se trae al frente la tarea de iGARAGE (permiso REORDER_TASKS); el startActivity queda de respaldo
            try { ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).moveTaskToFront(getTaskId(), 0); }
            catch (Throwable e) { BtBridge.log("moveTaskToFront: " + e); }
            try {
                startActivity(new Intent(Main.this, Main.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            } catch (Throwable e) { BtBridge.log("no se pudo volver: " + e); }
        }}, prefs.getInt("bt_return_ms", clwBt ? 2000 : 2500));
        return true;
    }

    @Override
    protected void onDestroy() {
        try { if (voz != null) voz.stop(); } catch (Throwable ignored) { Guard.soft(ignored); }
        encendido.stop();
        somnolencia.destroy();
        bienvenida.removeWelcome();
        try { if (welcomeVoice != null) welcomeVoice.shutdown(); } catch (Throwable ignored) { Guard.soft(ignored); }
        // fuera del hilo de la pantalla: en Android 17 (S23) quitar el observador llegó a esperar 12 s al sistema
        final android.content.ContentResolver cres = getContentResolver();
        final android.database.ContentObserver o1 = brightObs, o2 = lightsObs;
        new Thread(new Runnable() { public void run() {
            try { if (o1 != null) cres.unregisterContentObserver(o1); } catch (Throwable ignored) { Guard.soft(ignored); }
            try { if (o2 != null) cres.unregisterContentObserver(o2); } catch (Throwable ignored) { Guard.soft(ignored); }
        }}, "GarageObsOff").start();
        h.removeCallbacks(themeRecheck);
        stopFyt();
        try { unregisterReceiver(screenReceiver); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { prefs.unregisterOnSharedPreferenceChangeListener(backupWatch); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) { }
        try { unregisterReceiver(timeReceiver); } catch (Exception ignored) { }
        try { nowPlaying.stop(); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { unregisterReceiver(usbReceiver); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { unregisterReceiver(usbOffReceiver); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { bt.disconnect(); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { unregisterReceiver(btConnReceiver); } catch (Throwable ignored) { Guard.soft(ignored); }
        h.removeCallbacks(btTicker);
        h.removeCallbacks(aaWait);
        try { if (mediaWatcher != null) mediaWatcher.stop(); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { if (hcn != null) hcn.stop(); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { lm.removeUpdates(odoListener); } catch (Throwable ignored) { Guard.soft(ignored); }
        odoRunning = false;
        if (odoPending > 0) prefs.edit().putFloat("odo_gps_m", prefs.getFloat("odo_gps_m", 0) + odoPending).apply();
        Nav.shutdownTts();
        try { LinkServer.stop(); } catch (Throwable ignored) { Guard.soft(ignored); }
        Guard.stopWatchdog();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        somnolencia.onResume();
        youtube.onResume();
        if (Custom.rev != customRev) carbonoUi.customThemeArrived();   // iGarage Studio envió un tema mientras estábamos detrás
        if (videoCard != null) videoCard.onResume();
        Obd.addListener(obdWatch);
        try { aceite.odoFromObd(); } catch (Throwable ignored) { Guard.soft(ignored); }   // lo recorrido con el escáner mientras iGARAGE estaba detrás
        if (homeFixing && SDK < 29) h.postDelayed(new Runnable() { public void run() { inicioPred.homeResult(); } }, 700);
        immersive();
        if (SDK >= 23 && !askedPerms) {
            askedPerms = true;
            try { Modern.ensurePermissions(this, 77); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        if (mediaWatcher != null) mediaWatcher.start();
        guardUsb();
        maybeWeather();
        h.postDelayed(new Runnable() { public void run() { actualizaciones.autoChecks(); } }, 4000);
        updateClock();
        refreshStates();
        startGps();
        h.postDelayed(ticker, 1000);
        h.removeCallbacks(progressTick);
        h.post(progressTick);
        applyAaNotif(NotifArt.lastArt, NotifArt.lastTexts);
        hideIdle();
        idleReset();
        celular.syncLink();
        if (pendingPhoneOpen) {
            pendingPhoneOpen = false;
            LinkServer srv = LinkServer.get();
            if (srv != null && srv.state == LinkServer.CONNECTED) h.postDelayed(new Runnable() { public void run() {
                if (!resumed) return;
                if (celular.linkBtAudio()) { pendingPhoneOpen = true; return; }
                if (premium && Prem.mirage()) { mirageUi.renderMirageLink(); celular.linkWarn(); return; }   // Mirage Glass: ya se ve en su ventana
                celular.openPhonePanel();
            } }, 400);
        }
    }

    // ───────────────────────── pantalla en reposo (2.22, #27 / #28) ─────────────────────────
    // Tras X minutos sin tocar iGARAGE, la pantalla se pone negra con la hora, la fecha y la velocidad.
    // Viene apagada (idle_on). Un toque la quita (ese toque no llega a lo de abajo).

    static final int[] IDLE_MIN = {1, 2, 5, 10, 15, 30};
    static final int[] IDLE_COLORS = {0xFFFFFFFF, 0, 0xFF9AA0A8, 0xFFFFB13B};   // 0 = color de acento
    private FrameLayout idleView;
    private TextView idleClock, idleDate, idleSpeedTv;
    private Gauge idleGauge;
    private boolean idleSwallow;

    private final Runnable idleRun = new Runnable() { public void run() { showIdle(); } };

    void idleReset() {
        h.removeCallbacks(idleRun);
        if (prefs != null && prefs.getBoolean("idle_on", false))
            h.postDelayed(idleRun, prefs.getInt("idle_min", 2) * 60000L);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (idleView != null || idleSwallow) {
            // el toque que despierta la pantalla no hace nada más
            if (e.getAction() == MotionEvent.ACTION_DOWN) { hideIdle(); idleSwallow = true; }
            if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) { idleSwallow = false; idleReset(); }
            return true;
        }
        if (e.getAction() == MotionEvent.ACTION_DOWN) idleReset();
        return super.dispatchTouchEvent(e);
    }

    private int idleColor() {
        int c = IDLE_COLORS[Math.max(0, Math.min(IDLE_COLORS.length - 1, prefs.getInt("idle_color", 0)))];
        return c == 0 ? RED : c;
    }

    void showIdle() {
        if (root == null || idleView != null) return;
        float keep = s;
        s = uiS > 0 ? uiS : s;
        try { showIdle0(); } catch (Throwable ignored) { Guard.soft(ignored); } finally { s = keep; }
    }

    private void showIdle0() {
        int col = idleColor();
        float f = new float[]{1f, 1.25f, 1.5f}[Math.max(0, Math.min(2, prefs.getInt("idle_size", 0)))];
        int sp = prefs.getInt("idle_speed", prefs.getInt("speedo", 0));   // 0 digital, 1 analógico, 2 mixto, 3 sin velocidad
        boolean speedOn = sp != 3 && prefs.getBoolean("car_speed", true);
        if (!vertical && speedOn) f = Math.min(f, 1.25f);   // en horizontal, hora + velocímetro lado a lado deben caber en 1024
        FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(Color.BLACK);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.setGravity(Gravity.CENTER);
        idleClock = tv("", 150 * f, col, false);
        idleClock.setGravity(Gravity.CENTER);
        idleDate = tv("", 30 * f, col, false);
        idleDate.setGravity(Gravity.CENTER);
        idleDate.setAlpha(0.7f);
        idleDate.setPadding(0, (int) (10 * s), 0, 0);
        tc.addView(idleClock, new LinearLayout.LayoutParams(-2, -2));
        tc.addView(idleDate, new LinearLayout.LayoutParams(-2, -2));
        box.addView(tc, new LinearLayout.LayoutParams(-2, -2));
        if (speedOn) {
            View speed;
            float gap = 56 * s;
            if (sp == 0) {
                LinearLayout sv = new LinearLayout(this);
                sv.setOrientation(LinearLayout.HORIZONTAL);
                sv.setGravity(Gravity.BOTTOM);
                idleSpeedTv = tv("--", 110 * f, col, true);
                TextView u = tv(tarjetas.useMph() ? "mph" : "km/h", 30 * f, col, false);
                u.setAlpha(0.7f);
                u.setPadding((int) (10 * s), 0, 0, (int) (14 * s * f));
                sv.addView(idleSpeedTv);
                sv.addView(u);
                speed = sv;
            } else {
                idleGauge = new Gauge(this, s * f);
                idleGauge.setColors(RED, col, (col & 0x00FFFFFF) | 0xB0000000);
                idleGauge.setUnit(tarjetas.useMph());
                idleGauge.setNumber(sp == 2);
                speed = idleGauge;
            }
            int gs = (int) (260 * s * f);
            LinearLayout.LayoutParams lp = sp == 0 ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(gs, gs);
            if (vertical) lp.topMargin = (int) gap; else lp.leftMargin = (int) (gap * 1.5f);
            box.addView(speed, lp);
        }
        ov.addView(box, new FrameLayout.LayoutParams(-1, -1));
        idleView = ov;
        root.addView(ov, new FrameLayout.LayoutParams(-1, -1));
        updateIdleClock();
        setGps(lastOk, lastKmh);
    }

    private void hideIdle() {
        if (idleView == null) return;
        try { root.removeView(idleView); } catch (Throwable ignored) { Guard.soft(ignored); }
        idleView = null; idleClock = idleDate = idleSpeedTv = null; idleGauge = null;
    }

    private void updateIdleClock() {
        if (idleClock == null) return;
        Date now = new Date();
        String fmt = prefs.getString("clock", "auto");
        boolean h24 = "24".equals(fmt) || ("auto".equals(fmt) && android.text.format.DateFormat.is24HourFormat(this));
        idleClock.setText(I18n.sdf(h24 ? "HH:mm" : "h:mm").format(now));
        String d = I18n.sdf(I18n.datePattern()).format(now);
        idleDate.setText(d.substring(0, 1).toUpperCase(I18n.loc) + d.substring(1));
    }

    /** Android 6+: respuesta a la solicitud de permisos. */
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == Voz.REQ_MIC) { voz().onPermission(res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED); return; }
        if (req == Somnolencia.REQ_CAMERA) { somnolencia.onPermission(res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED); return; }
        if (req == ObdDialogs.REQ_BT_SCAN) {
            escaner.obdDialogs().onPermission(res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED);
            return;
        }
        if (req == REQ_BTEXP_W) {   // 2.38 (#79): con o sin permiso se sigue (sin él, se guarda en la carpeta de la app)
            h.post(new Runnable() { public void run() { exportarBt.btExport0(); } });
            return;
        }
        if (req == REQ_STORAGE_W) {   // con o sin permiso se sigue (sin él, el mapa se guarda en la carpeta de la app)
            h.post(new Runnable() { public void run() { personalizar.chooseMapToDownload(""); } });
            return;
        }
        if (req == REQ_VIDEO) {   // con permiso, la tarjeta vuelve a buscar los videos
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) rebuild();
            else toast("Sin permiso de almacenamiento no se pueden buscar videos");
            return;
        }
        if (req == REQ_STORAGE) {
            if (res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) personalizar.pickMapFile();
            else toast("Sin permiso de almacenamiento no se pueden buscar mapas");
            return;
        }
        if (req == REQ_BACKUP_W) { h.post(new Runnable() { public void run() { copias.backupSave0(); } }); return; }   // con o sin permiso se sigue
        if (req == REQ_BACKUP_R) { h.post(new Runnable() { public void run() { copias.backupRestore0(); } }); return; }
        if (req != 77 && req != 78) return;
        try { lm.removeUpdates(odoListener); } catch (Throwable ignored) { Guard.soft(ignored); }
        odoRunning = false;
        aceite.startOdo();
        stopGps();
        startGps();
        tarjetas.seedLastLocation();
        tarjetas.updateMapTag();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        somnolencia.onPause();
        youtube.onPause();
        if (videoCard != null) videoCard.onPause();
        Obd.removeListener(obdWatch);
        if (obdDlg != null) obdDlg.stopDiscovery();
        h.removeCallbacks(idleRun);
        stopGps();
        h.removeCallbacks(ticker);
        h.removeCallbacks(progressTick);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    /** Tema «Sistema»: la pantalla pasó a modo oscuro o claro (p. ej. al encender las luces): se cambia al instante. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        catalog = null; // La configuración puede cambiar los nombres localizados.
        appLabels = null;
        try {
            if (prefs == null || root == null || !themeUses("system")) return;
            int was = themeKey();
            applyTheme();
            if (was != themeKey()) { applyAccent(); rebuild(); }
        } catch (Throwable e) { Guard.log("Cambio de tema del sistema: " + e); }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        cajon.closeDrawer();
        if (i != null && i.getBooleanExtra("vehiculo", false)) h.post(new Runnable() { public void run() { escaner.openVehiclePanel(); } });
        if (i != null && i.getBooleanExtra("celular", false)) h.post(new Runnable() { public void run() { celular.openPhonePanel(); } });
        testHook(i);
    }

    /**
     * Solo en la versión de prueba (paquete .debug): permite que las pruebas automáticas abran cada pantalla
     * sin tocar coordenadas. adb shell am start -n com.garageos.launcher.debug/com.garageos.launcher.Main --es prueba VALOR
     * VALOR: saltar (omite el asistente), inicio, ajustes:N, fyt-demo:139,1170 (datos del carro de prueba), boton:N (menú del botón N), elegir:N (lista de apps del botón N),
     * cajon (todas las apps), musica (lista de música preferida), asistente, demo-barra (cambia los botones 3 y 4), idioma:es|en|pt|auto,
     * ultimo-aceite / ultimo-alto / unidad-aceite (recordatorio de aceite), ocultas / ocultar-demo / ocultar-limpiar (apps ocultas),
     * salir-fabrica (abre el launcher de fábrica), desactivar (apaga iGARAGE; solo lo usa salida.yml),
     * diseno:izq|der|sinauto|conauto|normal|compacta|lateral|plegar|base (diseño del inicio), sim:5 (1280x480).
     */
    private void testHook(Intent i) {
        if (i == null || !getPackageName().endsWith(".debug")) return;
        final String v = i.getStringExtra("prueba");
        if (v == null) return;
        if ("saltar".equals(v)) {
            prefs.edit().putBoolean("setup_done", true).putBoolean("home_never", true).apply();
            try { if (wizardDlg != null) wizardDlg.dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        h.postDelayed(new Runnable() { public void run() {
            try {
                if (!v.startsWith("bienvenida")) bienvenida.removeWelcome();
                if (settingsView != null) closeSettings();
                cajon.closeDrawer();
                if (v.startsWith("ajustes:")) showSettings(Integer.parseInt(v.substring(8)));
                // 2.38: bienvenida completa («bienvenida») o quieta en un instante («bienvenida:3500», en ms)
                else if ("bienvenida".equals(v)) bienvenida.showWelcome(-1);
                else if (v.startsWith("bienvenida:")) bienvenida.showWelcome(Long.parseLong(v.substring(11)));
                // encendido del vehículo («encendido:1» / «encendido:0») y alerta de sueño, sin cable ni cámara
                else if (v.startsWith("encendido:")) encendido.change(v.endsWith("1"), true);
                else if ("sueno-alerta".equals(v)) somnolencia.showAlert("prueba");
                // YouTube: «youtube:mapa», «youtube:dividir», «youtube:completa», «youtube:preguntar», «youtube:cerrar»
                else if (v.startsWith("youtube:")) {
                    String w = v.substring(8);
                    if ("cerrar".equals(w)) youtube.close(); else if ("preguntar".equals(w)) youtube.ask();
                    else youtube.open("mapa".equals(w) ? YouTubePanel.MAP : "dividir".equals(w) ? YouTubePanel.SPLIT : YouTubePanel.FULL);
                }
                // 2.47: avisos de «Abrir iGARAGE al encender» (Android 10+) y de «Volver a iGARAGE al tocar Inicio»
                else if ("aviso-superponer".equals(v)) exportarBt.askOverlay();
                else if ("aviso-inicio".equals(v)) exportarBt.askGuardAccess();
                // 2.38 (#79): lista de apps para exportar, y exportar todas a la memoria de la pantalla
                else if ("exportar-bt".equals(v)) exportarBt.btExport0();
                else if ("exportar-bt-todas".equals(v)) {
                    ComponentName g = btMusicApp();
                    exportarBt.btExportRun(BtExport.candidates(Main.this, g != null ? g.getPackageName() : null), Backup.primary());
                }
                else if (v.startsWith("boton:")) carbonoUi.dockMenu(Integer.parseInt(v.substring(6)), null);
                else if (v.startsWith("elegir:")) carbonoUi.pickDock(Integer.parseInt(v.substring(7)), null);
                else if ("cajon".equals(v)) cajon.openDrawer();
                // 2.41 (PR #82): editor de íconos de la primera app del cajón, e íconos propios de prueba a todas
                else if ("icono-editor".equals(v)) { List<ResolveInfo> l = cajon.iconTestApps(); if (!l.isEmpty()) cajon.editIcon(l.get(0)); }
                else if (v.startsWith("icono-demo:")) cajon.iconDemo(v.endsWith("1"));
                // 2.41 (#60): lo que pasa al encender con «Abrir una app al encender» (y «Reproducir al abrir»)
                else if ("al-encender".equals(v)) bienvenida.runBootApp(300);
                else if ("obd-demo".equals(v)) escaner.obdDialogs().choose("demo", I18n.t("Auto simulado"));
                else if ("obd-off".equals(v)) escaner.obdDialogs().turnOff();
                else if ("actualizacion-demo".equals(v)) {
                    // 2.35 r7: la ventana de «Nueva versión» con notas en español e inglés (sale la del idioma elegido)
                    Updates.Release r = new Updates.Release();
                    r.version = "9.9.9";
                    r.notes = "# iGARAGE 9.9.9\n\n- **Prueba.** Notas en español.\n\n[](#lang-en)\n# iGARAGE 9.9.9 (English)\n\n- **Test.** Notes in English.\n\n---\n**Cómo instalar:** …";
                    actualizaciones.updateDialog(r);
                }
                // 2.41: la misma ventana con la marca «[](#sin-aviso)» en las notas: sin el aviso contra estafas
                else if ("actualizacion-sin-aviso".equals(v)) {
                    Updates.Release r = new Updates.Release();
                    r.version = "9.9.9";
                    r.notes = "# iGARAGE 9.9.9\n\n- **Prueba.** Sin aviso.\n\n[](#sin-aviso)\n\n[](#lang-en)\n# iGARAGE 9.9.9 (English)\n\n- **Test.** No notice.";
                    actualizaciones.updateDialog(r);
                }
                else if ("obd-elegir".equals(v)) escaner.obdDialogs().pickAdapter();
                else if ("obd-usb".equals(v)) escaner.obdDialogs().pickUsb();
                else if (v.startsWith("obd-addr:")) escaner.obdDialogs().choose(v.substring(9), "Prueba " + v.substring(9));
                else if (v.startsWith("obd-vel-demo:")) { obdSpeedDemo = v.endsWith("1"); showSpeed(); }
                // 2.35: tarjeta del centro. centro:solo (solo mapa) | centro:mapa / centro:video (carrusel en esa página)
                else if (v.startsWith("centro:")) {
                    String c = v.substring(7);
                    prefs.edit().putString("center_card", "solo".equals(c) ? "map" : "both").putInt("center_page", "video".equals(c) ? 1 : 0).apply();
                    rebuild();
                }
                else if (v.startsWith("pagina:")) { if (centerPager != null) centerPager.flip(Integer.parseInt(v.substring(7))); }
                else if (v.startsWith("cabina:")) { String k = v.substring(7); cockpitUi.ckSetWide(k.startsWith("1"), k.endsWith("a")); }   // 1/0, «a» = con animación
                // velocidad para el video: «video-vel:0», «video-vel:40», «video-vel:nan» (sin datos), «video-vel:x» (la real)
                // 1.12.13: herramienta del asistente sin audio: «voz:self.theme.set_accent|{"color":"Miami Blue"}»
                else if (v.startsWith("voz:")) {
                    String rest = v.substring(4);
                    int bar = rest.indexOf('|');
                    String res = voz().test(bar < 0 ? rest : rest.substring(0, bar), bar < 0 ? null : new org.json.JSONObject(rest.substring(bar + 1)));
                    Voz.log("prueba " + rest + " → " + res);
                    toast(res);
                }
                else if (v.startsWith("video-vel:")) {
                    String k = v.substring(10);
                    testKmhOn = !"x".equals(k);
                    testKmh = "nan".equals(k) || !testKmhOn ? Float.NaN : Float.parseFloat(k);
                }
                else if (v.startsWith("video-modo:")) { if (videoCard != null) tarjetas.videoMode(videoCard, Integer.parseInt(v.substring(11))); }
                else if (v.startsWith("video-aviso:")) { prefs.edit().putString("video_moving", v.endsWith("cover") ? "cover" : "ask").apply(); }
                else if ("video-elegir".equals(v)) { if (videoCard != null) personalizar.pickVideo(videoCard); }
                // 2.35 r3: selector en los almacenamientos («video-elegir:arriba») o en una carpeta («video-elegir:/ruta»)
                else if (v.startsWith("video-elegir:")) { String a = v.substring(13); if (videoCard != null) personalizar.pickVideo(videoCard, "arriba".equals(a) ? "" : a); }
                // toca la fila n del selector abierto (carpeta: entra; video: lo elige)
                else if (v.startsWith("video-fila:")) { if (videoPicker != null) videoPicker.tapRow(Integer.parseInt(v.substring(11))); }
                // controles a la vista (con la línea de tiempo) y saltar a un segundo
                else if ("video-controles".equals(v)) { if (videoCard != null) videoCard.showControls(); }
                else if (v.startsWith("video-ir:")) { if (videoCard != null) videoCard.seekTest(Integer.parseInt(v.substring(9)) * 1000); }
                else if ("video-cuidado".equals(v)) { if (videoCard != null) personalizar.confirmVideoMoving(videoCard); }
                else if ("video-diag".equals(v)) { personalizar.showVideoDiag(); }
                else if (v.startsWith("explorar:")) { if (liveMap != null) { if (v.endsWith("1")) liveMap.explore(); else liveMap.follow(); } }
                else if (v.startsWith("explorar-zoom:")) { if (liveMap != null) { int d = Integer.parseInt(v.substring(14)); for (int k = 0; k < Math.abs(d); k++) liveMap.zoomBy(d > 0 ? 1 : -1); } }
                else if ("obd-panel".equals(v)) escaner.openVehiclePanel();
                // 2.44: pantalla del celular (iGarage Connect)
                else if ("celular-panel".equals(v)) celular.openPhonePanel();
                else if ("celular-cerrar".equals(v)) { if (ppanel != null) ppanel.closeNow(); }
                else if (v.startsWith("celular-ampliar:")) { if (ppanel != null) ppanel.setExpanded(v.endsWith("1")); }
                else if ("celular-ajustes".equals(v)) showSettings(C_CONN);
                else if ("celular-lento".equals(v)) { LinkServer ls = LinkServer.get(); if (ls != null) ls.debugSlower(); }
                // 2.45: control táctil: toque o arrastre sobre el video (fracciones 0-1) y botones Atrás/Inicio/Recientes (0-2)
                else if (v.startsWith("celular-tocar:")) {
                    String[] xy = v.substring(14).split(",");
                    float x = Float.parseFloat(xy[0]), y = Float.parseFloat(xy[1]);
                    if (ppanel != null) ppanel.debugTouch(x, y, x, y);
                }
                else if (v.startsWith("celular-arrastrar:")) {
                    String[] q = v.substring(18).split(",");
                    if (ppanel != null) ppanel.debugTouch(Float.parseFloat(q[0]), Float.parseFloat(q[1]), Float.parseFloat(q[2]), Float.parseFloat(q[3]));
                }
                else if (v.startsWith("celular-tecla:")) { if (ppanel != null) ppanel.debugNav(Integer.parseInt(v.substring(14))); }
                else if (v.startsWith("fondo-raiz:")) {          // diagnóstico: quita/pone el fondo del tema premium
                    if (premBgHolder != null) {
                        if (v.endsWith("0")) premBgHolder.setBackgroundColor(BG);
                        else if (premBg != null) premBgHolder.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(), premBg));
                    }
                }
                else if (v.startsWith("celular-fondo:")) { if (ppanel != null) ppanel.debugBackdrop(v.endsWith("1")); }
                else if (v.startsWith("tablero:")) { if (board != null) board.setVisibility(v.endsWith("1") ? View.VISIBLE : View.INVISIBLE); }
                // diagnóstico: qué vistas visibles hay en un punto de la pantalla (px), al logcat «GarageVistas»
                else if (v.startsWith("vistas-en:")) {
                    String[] xy = v.substring(10).split(",");
                    celular.dumpViewsAt(getWindow().getDecorView(), Integer.parseInt(xy[0]), Integer.parseInt(xy[1]), 0);
                }
                else if (v.startsWith("celular-acceso:")) phost.pickSlot(Integer.parseInt(v.substring(15)));
                else if (v.startsWith("celular-acceso-menu:")) phost.slotMenu(Integer.parseInt(v.substring(20)));
                else if (v.startsWith("obd-ajustes:")) { settingsSub = v.substring(12); showSettings(C_VEHICLE); }
                else if ("ocultas".equals(v)) cajon.manageHidden(null);
                else if ("salir-fabrica".equals(v)) inicioPred.openFactoryLauncher();
                else if (v.startsWith("aa-simular:")) {
                    // simula Android Auto conectado (solo iGARAGE Prueba, se pierde al cerrar la app)
                    aaSim = v.endsWith("1");
                    aaCheckedAt = 0;
                }
                else if (v.startsWith("aa-rcc:")) {
                    // canción por el control remoto de Open Headunit, sin tiempo: «aa-rcc:Título,duración_s»
                    // (con coma: «|» lo corta la consola del equipo)
                    String[] a = v.substring(7).split(",");
                    NowPlaying.Track t = new NowPlaying.Track();
                    t.origin = "rcc"; t.title = a[0].replace('_', ' '); t.artist = "iGARAGE"; t.source = "Android Auto";
                    t.durationMs = a.length > 1 ? Long.parseLong(a[1]) * 1000 : -1; t.playing = true;
                    showTrack(t);
                }
                else if (v.startsWith("hcn-sim:")) {
                    // reproductor de una pantalla HCN: «hcn-sim:ruta,estado,posición_s,duración_s» (ruta vacía = nada)
                    String[] a = v.substring(8).split(",", -1);
                    Hcn.simulate(a[0], a.length > 1 ? a[1] : "start", a.length > 2 ? Integer.parseInt(a[2]) : 0,
                            a.length > 3 ? Integer.parseInt(a[3]) : 0);
                }
                else if (v.startsWith("avrcp-sim:") && SDK >= 21) {
                    // aviso del Bluetooth del sistema: «avrcp-sim:Título,Artista,estado,posición_s,duración_s»
                    // (título «-» = solo estado; estado 3 sonando, 2 en pausa, -1 sin estado)
                    String[] a = v.substring(10).split(",", -1);
                    String ti = "-".equals(a[0]) ? null : a[0].replace('_', ' ');
                    sendBroadcast(AvrcpMeta.testIntent(ti, a.length > 1 ? a[1].replace('_', ' ') : null,
                            a.length > 2 ? Integer.parseInt(a[2]) : 3, a.length > 3 ? Long.parseLong(a[3]) * 1000 : 0,
                            a.length > 4 ? Long.parseLong(a[4]) * 1000 : 0));
                }
                else if ("diag-reproductor".equals(v)) showPlayerDiag();
                else if ("caratula-prueba".equals(v)) exportarBt.testCovers();   // 2.36: prueba de la carátula por internet
                else if (v.startsWith("pista-sin-caratula:")) {
                    // 2.36: canción por Bluetooth sin carátula, para la búsqueda en internet: «pista-sin-caratula:Título,Artista»
                    String[] a = v.substring(19).split(",");
                    curTitle = a[0].replace('_', ' '); curArtist = a.length > 1 ? a[1].replace('_', ' ') : null; curSource = "Bluetooth";
                    curArt = null; durMs = 215000; posBaseMs = 30000; posBaseAt = SystemClock.elapsedRealtime(); posKnown = true; playingState = true;
                    exportarBt.renderTrack();
                }
                else if (v.startsWith("aa-notif:")) {
                    // notificación de Open Headunit con el tiempo: «aa-notif:Título,posición_s,duración_s»
                    String[] a = v.substring(9).split(",");
                    long ps = Long.parseLong(a[1]), ds = Long.parseLong(a[2]);
                    String prog = String.format(Locale.US, "%02d:%02d / %02d:%02d", ps / 60, ps % 60, ds / 60, ds % 60);
                    java.util.List<String> tx = new java.util.ArrayList<String>();
                    tx.add(a[0].replace('_', ' ')); tx.add("iGARAGE"); tx.add(prog);
                    NotifArt.lastTitle = tx.get(0); NotifArt.lastArtist = "iGARAGE";
                    NotifArt.lastPosMs = ps * 1000; NotifArt.lastDurMs = ds * 1000; NotifArt.lastPlaying = Boolean.TRUE;
                    NotifArt.lastTexts = tx; NotifArt.lastAt = SystemClock.elapsedRealtime();
                    applyAaNotif(curArt, tx);
                }
                else if ("pista-demo".equals(v) || v.startsWith("pista-demo:")) {
                    // canción de ejemplo con duración y posición, para ver la línea de tiempo en las capturas
                    // («pista-demo:Night_Drive» cambia el título; «_» = espacio)
                    curTitle = v.length() > 11 ? v.substring(11).replace('_', ' ') : "Canción de prueba"; curArtist = "iGARAGE"; curSource = "Bluetooth";
                    durMs = 215000; posBaseMs = 68000; posBaseAt = SystemClock.elapsedRealtime(); posKnown = true; playingState = false;
                    // carátula de ejemplo (degradado con una nota), sin portadas reales
                    int az = 400;
                    Bitmap art = Bitmap.createBitmap(az, az, Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas cv = new android.graphics.Canvas(art);
                    android.graphics.Paint gp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    gp.setShader(new android.graphics.LinearGradient(0, 0, az, az, 0xFFFF5A36, 0xFFB0124A, android.graphics.Shader.TileMode.CLAMP));
                    cv.drawRect(0, 0, az, az, gp);
                    Bitmap note = asset("ic/music_note.png");
                    if (note != null) cv.drawBitmap(note, null, new android.graphics.RectF(az * 0.3f, az * 0.3f, az * 0.7f, az * 0.7f), null);
                    curArt = art;
                    exportarBt.renderTrack();
                }
                else if ("tema:claro".equals(v) || "tema:oscuro".equals(v) || "tema:sistema".equals(v)) {
                    prefs.edit().putString("theme", "tema:claro".equals(v) ? "light" : "tema:sistema".equals(v) ? "system" : "dark").apply();
                    applyThemeNow(); applyAccent(); rebuild();
                }
                else if ("nav-buscar".equals(v)) carbonoUi.openNavSearch();
                else if ("nav-salir".equals(v)) carbonoUi.stopInternalNav();
                else if ("trafico-demo".equals(v)) {
                    // SIMULACIÓN: un embotellamiento a ~600 m y un accidente a ~1,4 km por delante en la ruta activa,
                    // con su retraso, como si los hubiera reportado el servicio de tráfico
                    Nav.Route r = Nav.active;
                    if (r == null || r.cumDistM == null || r.pts == null) toast("Primero inicia una ruta");
                    else {
                        double along = Math.max(0, r.totalDistM - Nav.remDistM);
                        double[][] demo = {{600, 6, 420}, {1400, 1, 300}};   // metros por delante, categoría, retraso (s)
                        r.incidents.clear();
                        for (double[] q : demo) {
                            double d = Math.min(r.totalDistM - 30, along + q[0]);
                            int k = 0;
                            while (k < r.cumDistM.length - 1 && r.cumDistM[k] < d) k++;
                            Nav.Incident inc = new Nav.Incident();
                            inc.lat = r.pts[2 * k]; inc.lon = r.pts[2 * k + 1];
                            inc.category = (int) q[1]; inc.delayS = (int) q[2];
                            inc.desc = (inc.category == 1 ? "Accidente · un carril cortado" : "Embotellamiento · tráfico detenido") + " (simulado)";
                            r.incidents.add(inc);
                        }
                        r.trafficDelayS = 720;
                        Nav.trafficDelayS = (int) Math.round(r.trafficDelayS * (Nav.remDistM / Math.max(1, r.totalDistM)));
                        tarjetas.updateNavHud();
                        if (liveMap != null) liveMap.invalidate();
                        toast("2 incidentes en la ruta (simulados)");
                        android.util.Log.w("GarageNav", "trafico-demo: " + r.incidents.size() + " incidentes, +" + Nav.trafficDelayS + " s");
                    }
                }
                else if (v.startsWith("nav-ir:")) {
                    // nav-ir:lat,lon,nombre — solo para capturas de la revisión
                    String[] a = v.substring(7).split(",");
                    Nav.Place pl = new Nav.Place();
                    pl.lat = Double.parseDouble(a[0]); pl.lon = Double.parseDouble(a[1]);
                    pl.name = a.length > 2 ? a[2] : "Destino";
                    android.util.Log.w("GarageNav", "nav-ir desde " + wLat + "," + wLon + " a " + v);
                    carbonoUi.startInternalNav(pl);
                }
                else if (v.startsWith("tema-gratis:")) {
                    // tema-gratis:N aplica el tema N (1-4) como al tocar su tarjeta
                    int n = Integer.parseInt(v.substring(12)) - 1;
                    if (n >= 0 && n < FREE_THEMES.length) personalizar.applyFreeTheme(FREE_THEMES[n]);
                }
                // 2.46: Mirage Glass. mirage-fondo abre la ventana del fondo; mirage-tocar:x,y toca el video de su ventana;
                // mirage-ampliar abre el panel ampliado (le presta el video) y celular-cerrar lo devuelve
                else if ("mirage-fondo".equals(v)) mirageUi.mirageWallDialog();
                else if (v.startsWith("mirage-tocar:")) {
                    String[] a = v.substring(13).split(",");
                    if (mgLink != null) mgLink.debugTouch(Float.parseFloat(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[0]), Float.parseFloat(a[1]));
                }
                else if ("mirage-ampliar".equals(v)) mirageUi.mirageExpand();
                else if (v.startsWith("tema-premium:")) {
                    // tema-premium:aurora lo aplica; «tema-premium:» lo quita
                    carbonoUi.applyPremium(v.length() > 13 ? v.substring(13) : null);
                }
                else if ("solo-mapa-anim".equals(v)) auroraUi.toggleMapOnly();
                else if (v.startsWith("foto-demo:")) {
                    // foto-demo:recorte (fondo transparente), foto-demo:normal (con fondo), «foto-demo:» la quita
                    String k = v.substring(10);
                    if (k.length() == 0) CarPhoto.delete(Main.this);
                    else {
                        Bitmap b = Bitmap.createBitmap(600, 260, Bitmap.Config.ARGB_8888);
                        android.graphics.Canvas cv = new android.graphics.Canvas(b);
                        if ("normal".equals(k)) cv.drawColor(0xFF8899AA);
                        android.graphics.Paint pp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                        pp.setColor(0xFFC0392B);
                        cv.drawRoundRect(new android.graphics.RectF(40, 110, 560, 200), 40, 40, pp);
                        cv.drawRoundRect(new android.graphics.RectF(170, 50, 430, 140), 50, 50, pp);
                        pp.setColor(0xFF111111);
                        cv.drawCircle(160, 200, 42, pp);
                        cv.drawCircle(440, 200, 42, pp);
                        CarPhoto.save(Main.this, b);
                    }
                    rebuild();
                }
                else if (v.startsWith("foto-vacia:")) {
                    // imágenes promocionales: en Cobalto, el recuadro de la foto sin el aviso «Toca para poner…»
                    // (se pone la foto al armar la imagen); su posición queda en logcat (GaragePromo)
                    emptyPhotoSlot = v.endsWith("1");
                    rebuild();
                }
                else if (v.startsWith("solo-mapa:")) {
                    prefs.edit().putBoolean("prem_map_only", v.endsWith("1")).apply();
                    rebuild();
                }
                else if (v.startsWith("pestana-temas:")) {
                    // 2.42: pestana-temas:0|1 abre Personalización en Temas gratis o Temas premium;
                    // «pestana-temas:1:faro» además muestra la miniatura de Faro en el otro modo (su selector)
                    String[] a = v.substring(14).split(":");
                    styleTab = "1".equals(a[0]) ? 1 : 0;
                    if (a.length > 1) styleFlip.add(a[1]);
                    showSettings(C_STYLE);
                }
                else if (v.startsWith("vista-temas:")) {
                    // vista-temas:h|v elige la vista previa de Personalización
                    stylePreview = "v".equals(v.substring(12)) ? 1 : 0;
                    stylePreviewFor = vertical;
                    showSettings(C_STYLE);
                }
                else if (v.startsWith("fyt-demo:")) {
                    // fyt-demo:139,1170 = 13,9 V y 17 °C, como si llegaran de com.syu.ms (con «Datos del carro» activado)
                    String[] a = v.substring(9).split(",");
                    if (fyt != null) {
                        fyt.voltDeci = Integer.parseInt(a[0].trim());
                        if (a.length > 1) fyt.tempDeci = Integer.parseInt(a[1].trim()) - 1000;
                        updateCarData();
                    }
                }
                else if ("reposo".equals(v)) h.postDelayed(new Runnable() { public void run() { showIdle(); } }, 1500);
                else if (v.startsWith("pref:") && v.indexOf('=') > 5) {
                    // pref:clave=valor (true/false, número o texto); «pref:clave=» la borra
                    String k = v.substring(5, v.indexOf('=')), val = v.substring(v.indexOf('=') + 1);
                    SharedPreferences.Editor e = prefs.edit();
                    if (val.length() == 0) e.remove(k);
                    else if (val.startsWith("s:")) e.putString(k, val.substring(2));   // texto aunque parezca número («pref:clock=s:12»)
                    else if ("true".equals(val) || "false".equals(val)) e.putBoolean(k, Boolean.parseBoolean(val));
                    else if (val.matches("-?\\d{1,9}")) e.putInt(k, Integer.parseInt(val));
                    else e.putString(k, val);
                    e.apply();
                    if (k.startsWith("fyt_data") || "hw".equals(k)) { stopFyt(); startFyt(); }
                    if (k.startsWith("link_")) celular.syncLink();
                    applyThemeNow(); applyAccent(); rebuild();
                }
                else if (v.startsWith("diseno:")) {
                    // diseno:izq|der|sinauto|conauto|normal|compacta|lateral|base  (base = como viene)
                    String d = v.substring(7);
                    SharedPreferences.Editor e = prefs.edit();
                    if ("izq".equals(d)) e.putString("player_side", "left");
                    else if ("der".equals(d)) e.putString("player_side", "right");
                    else if ("sinauto".equals(d)) e.putBoolean("show_car", false);
                    else if ("conauto".equals(d)) e.putBoolean("show_car", true);
                    else if ("normal".equals(d) || "compacta".equals(d) || "lateral".equals(d))
                        e.putString("dock_mode", "lateral".equals(d) ? "side" : "compacta".equals(d) ? "compact" : "normal");
                    else if ("plegar".equals(d)) e.putBoolean("aa_panel_open", false);
                    else if ("sinnombres".equals(d)) e.putBoolean(Ix3.labelKey(), false);
                    else if ("railizq".equals(d) || "railder".equals(d)) e.putString("rail_side", "railizq".equals(d) ? "left" : "right");
                    else if ("siniconos".equals(d)) e.putBoolean("status_icons", false);
                    else if ("sinvelocidad".equals(d)) e.putBoolean("car_speed", false);
                    else if ("sinaceite".equals(d)) e.putBoolean("oil_home", false);
                    else if ("sinreproductor".equals(d)) e.putBoolean("show_player", false);
                    else if (d.startsWith("conexion-")) e.putString("conn_buttons", d.substring(9));
                    else if (d.startsWith("nav-")) e.putInt("nav_btn_size", Integer.parseInt(d.substring(4)));
                    else if ("navizq".equals(d)) e.putString("nav_btn_side", "left");
                    else if ("sinbarra".equals(d)) e.putString("dock_mode", "none");
                    else if (d.startsWith("velo-")) e.putInt("speedo", Integer.parseInt(d.substring(5)));
                    else if ("velomapa".equals(d)) e.putBoolean("map_gauge", true);
                    else if (d.startsWith("esquina-")) e.putString("map_gauge_corner", d.substring(8));
                    else if (d.startsWith("velotam-")) e.putInt("map_gauge_size", Integer.parseInt(d.substring(8)));
                    else if (d.startsWith("botones-")) e.putInt("dock_count", Integer.parseInt(d.substring(8)));
                    else if (d.startsWith("iconos-")) e.putInt("dock_icon_size", Integer.parseInt(d.substring(7)));
                    else if ("estiloapps".equals(d)) e.putString("dock_style", "apps");
                    else if (d.startsWith("letra-")) e.putInt("font_size", Integer.parseInt(d.substring(6)));
                    else if ("base".equals(d)) e.remove("player_side").remove("show_car").remove("dock_mode").remove("aa_panel_open")
                            .remove("dock_labels").remove("ix3_dock_labels").remove("rail_side").remove("status_icons").remove("car_speed").remove("oil_home")
                            .remove("show_player").remove("conn_buttons").remove("nav_btn_size").remove("nav_btn_side")
                            .remove("dock_count").remove("dock_icon_size").remove("dock_style").remove("font_size")
                            .remove("speedo").remove("map_gauge").remove("map_gauge_corner").remove("map_gauge_size");
                    e.apply();
                    rebuild();
                }
                else if ("desactivar".equals(v) && !inicioPred.otherHomes().isEmpty()) inicioPred.disableSelf(inicioPred.otherHomes().get(0));   // solo instalador.yml
                else if ("musica".equals(v)) inicioPred.pickFor("music_app", "Música", null);
                else if ("asistente".equals(v)) wizard();
                else if (v.startsWith("idioma:")) setLanguage(v.substring(7));
                else if ("fijar-inicio".equals(v)) inicioPred.makeDefaultHome();
                else if (v.startsWith("sim:")) { prefs.edit().putInt("sim_screen", Integer.parseInt(v.substring(4))).apply(); rebuild(); }
                else if ("diag-mapa".equals(v)) tarjetas.showMapDiag();
                else if (v.startsWith("bt-probar:")) { prefs.edit().putString("btaudio", v.substring(10)).apply(); openBtAudioApp(true); }
                else if ("clima".equals(v)) tarjetas.showWeatherDetail();
                else if (v.startsWith("vel:")) { float kv = Float.parseFloat(v.substring(4)); setGps(true, kv); }
                else if (v.startsWith("pack:")) { prefs.edit().putString("icon_pack", v.substring(5)).putString("dock_style", "apps").apply(); rebuild(); }
                else if ("demo-aceite".equals(v)) {
                    prefs.edit().putBoolean("oil_on", true).putFloat("odo_base_km", 44200).putFloat("odo_gps_m", 0)
                        .putFloat("oil_last_km", 40000).putFloat("oil_interval_km", 5000).putFloat("oil_snooze_km", 0).apply();
                    rebuild();
                }
                else if ("aviso-aceite".equals(v)) {
                    prefs.edit().putFloat("odo_base_km", 45100).putFloat("odo_gps_m", 0).putFloat("oil_snooze_km", 0).apply();
                    oilLater = false; rebuild(); aceite.oilAlert();
                }
                else if ("menu-aceite".equals(v)) aceite.oilMenu();
                else if ("demo-mant".equals(v)) {
                    long day = 86400000L, now2 = System.currentTimeMillis();
                    prefs.edit().putString("maint", "[{\"t\":\"air\",\"km\":15000,\"mo\":12,\"lkm\":31000,\"ld\":" + (now2 - 200 * day)
                        + "},{\"t\":\"insurance\",\"km\":0,\"mo\":12,\"ld\":" + (now2 - 350 * day) + "},{\"n\":\"Llantas nuevas\",\"km\":40000,\"mo\":0,\"lkm\":20000},{\"t\":\"wash\",\"km\":0,\"mo\":0,\"dd\":14,\"tu\":\"w\",\"ld\":"
                        + (now2 - 9 * day) + "}]").apply();
                    maintLater = false; rebuild();
                }
                else if ("aviso-mant".equals(v)) { maintLater = false; oilLater = false; mant.maintAlert(); }
                else if ("menu-mant".equals(v)) mant.taskMenu(0);
                else if ("tiempo-mant".equals(v)) mant.askTime(I18n.t("¿Cada cuánto tiempo?"), 2, 'w', new TimeCb() { public void on(long n, char u) { } });
                else if ("ultimo-aceite".equals(v)) aceite.askLast(null);
                else if ("ultimo-alto".equals(v)) aceite.saveLast(aceite.odoKm() / 0.621371f, null);   // el caso del issue #7: el número en millas
                else if ("unidad-aceite".equals(v)) { prefs.edit().putString("speed_unit", "auto").remove("maint_unit").apply(); aceite.askOilUnit(new Runnable() { public void run() { } }); }
                else if ("ocultar-demo".equals(v) && !apps.isEmpty()) {
                    java.util.HashSet<String> hs = new java.util.HashSet<String>();
                    hs.add(Cajon.compKey(apps.get(0)));
                    if (apps.size() > 1) hs.add(Cajon.compKey(apps.get(1)));
                    cajon.saveHidden(hs); cajon.closeDrawer(); cajon.openDrawer();
                }
                else if ("ocultar-limpiar".equals(v)) { prefs.edit().remove("hidden_apps").apply(); cajon.closeDrawer(); }
                else if ("navegar-aqui".equals(v)) tarjetas.askNavHere(4.6097, -74.0817);   // 2.37: ventana del toque largo (PR #69)
                else if (v.startsWith("carro:")) {   // carro:abajo | carro:centro (#68)
                    boolean low = "abajo".equals(v.substring(6));
                    prefs.edit().putInt("map_car_pos", low ? 1 : 0).apply(); LiveMapView.carLow = low;
                    if (liveMap != null) liveMap.invalidate();
                }
                else if (v.startsWith("rumbo:")) {
                    prefs.edit().putBoolean("map_heading", "1".equals(v.substring(6))).apply(); LiveMapView.headingUp = "1".equals(v.substring(6)); rebuild();
                    h.postDelayed(new Runnable() { public void run() {
                        if (liveMap == null) return;
                        Location l = new Location(LocationManager.GPS_PROVIDER);
                        l.setLatitude(4.6533); l.setLongitude(-74.0836); l.setBearing(45); l.setSpeed(12); l.setTime(System.currentTimeMillis());
                        tarjetas.feedMap(l);
                    }}, 1500);
                }
                // 2.43: «mapa-3d:1|0» (vista inclinada), «calle:1|0» (nombre de la calle), «calle-demo:texto» (nombre fijo)
                else if (v.startsWith("mapa-3d:")) {
                    boolean on = v.endsWith("1");
                    prefs.edit().putBoolean("map_tilt", on).apply(); LiveMapView.tilt3d = on;
                    if (liveMap != null) liveMap.invalidate();
                }
                else if (v.startsWith("calle:")) {
                    boolean on = v.endsWith("1");
                    prefs.edit().putBoolean("map_road_name", on).apply(); LiveMapView.roadLabel = on;
                    if (!on) RoadName.clear();
                    if (liveMap != null) liveMap.invalidate();
                }
                else if (v.startsWith("calle-demo:")) {
                    String nm = v.substring(11).replace('_', ' ');   // «_» = espacio (adb corta en los espacios)
                    roadDemo = nm.length() > 0;
                    RoadName.demo(roadDemo ? nm : null, wLat, wLon);
                    if (liveMap != null) liveMap.invalidate();
                }
                else if (v.startsWith("mapa-archivo:")) {
                    prefs.edit().putString("map_file", v.substring(13)).apply();
                    LiveMapView.loadFile(Main.this); rebuild();
                }
                else if (v.startsWith("mapa-zoom:")) { if (liveMap != null) liveMap.setZoom(Integer.parseInt(v.substring(10))); }
                else if ("mapa-buscar".equals(v)) personalizar.pickMapFile();
                // P3 (versión Play, Android 11+): los selectores de Android para la carpeta de videos y el .map
                else if (Canal.PLAY && "saf-videos".equals(v)) personalizar.pickVideoTree(false);
                else if (Canal.PLAY && "saf-mapa".equals(v)) personalizar.pickMapDocument();
                else if (Canal.PLAY && "saf-foto".equals(v)) browseImages();
                // P6: carpeta de videos (quitar una carpeta elegida), Android Auto sin app y diagnóstico
                else if ("carpeta-videos".equals(v)) personalizar.pickVideoDir();
                else if ("abrir-aa".equals(v)) inicioPred.openAndroidAuto();
                else if (Canal.PLAY && "diag-exportar".equals(v)) runDiag();
                else if ("mapa-diag".equals(v)) tarjetas.showMapDiag();
                else if (v.startsWith("mapa-nombres:")) {
                    // registro (GarageMapas) con el nombre que la lista de descargas le da a cada archivo de una carpeta
                    final String folder = v.substring(13);
                    new Thread(new Runnable() { public void run() {
                        try {
                            for (MapDownload.Entry e : MapDownload.list(folder))
                                android.util.Log.w("GarageMapas", e.path + " = " + e.name);
                        } catch (Throwable e) { android.util.Log.w("GarageMapas", folder + " error " + e); }
                    }}).start();
                }
                else if (v.startsWith("mapa-lista")) personalizar.chooseMapToDownload(v.length() > 11 ? v.substring(11) : "");
                else if (v.startsWith("mapa-descargar:")) { String pth = v.substring(15); MapDownload.start(Main.this, pth, pth.substring(pth.lastIndexOf('/') + 1)); }
                else if ("mapa-pausar".equals(v)) MapDownload.stop(false);
                else if ("mapa-continuar".equals(v)) MapDownload.resume(Main.this);
                else if ("mapa-mover".equals(v)) {
                    // 20 posiciones, una por segundo, a ~43 km/h hacia el noreste (para ver el movimiento suave)
                    final double la0 = !Double.isNaN(wLat) ? wLat : 6.2442, lo0 = !Double.isNaN(wLon) ? wLon : -75.5680;
                    for (int i = 0; i < 20; i++) {
                        final int n = i;
                        h.postDelayed(new Runnable() { public void run() {
                            Location l = new Location(LocationManager.GPS_PROVIDER);
                            l.setLatitude(la0 + n * 0.000085); l.setLongitude(lo0 + n * 0.000085);
                            l.setBearing(45); l.setSpeed(12); l.setTime(System.currentTimeMillis());
                            tarjetas.feedMap(l);
                        }}, i * 1000L);
                    }
                }
                else if (v.startsWith("unidad:")) { prefs.edit().putString("speed_unit", v.substring(7)).apply(); rebuild(); }
                else if ("odo-sim".equals(v)) {
                    // 300 posiciones a 25 m una de otra, una por segundo (90 km/h): deben sumar 7,5 km
                    float before = aceite.odoKm();
                    odoLast = null;
                    long t0 = System.currentTimeMillis();
                    float expect = 0;
                    Location prev = null;
                    for (int i = 0; i <= 300; i++) {
                        Location l = new Location(LocationManager.GPS_PROVIDER);
                        l.setLatitude(4.6 + i * 25 / 111320.0); l.setLongitude(-74.08); l.setTime(t0 + i * 1000L);
                        aceite.odoStep(l);
                        if (prev != null) expect += prev.distanceTo(l) / 1000f;
                        prev = l;
                    }
                    // un salto imposible (50 km en 1 s) no debe sumarse
                    Location j = new Location(LocationManager.GPS_PROVIDER);
                    j.setLatitude(5.05); j.setLongitude(-74.08); j.setTime(t0 + 301000L);
                    aceite.odoStep(j);
                    prefs.edit().putFloat("odo_gps_m", prefs.getFloat("odo_gps_m", 0) + odoPending).apply();
                    odoPending = 0;
                    aceite.updateOilBadge();
                    float got = aceite.odoKm() - before;
                    Guard.log("PRUEBA odo-sim: ok=" + (Math.abs(got - expect) < 0.05f && expect > 7) + " sumo=" + got + " esperado=" + expect);
                }
                else if ("verificar-apk".equals(v)) {
                    boolean own = inicioPred.verifyApk(new File(getPackageCodePath()));
                    boolean other = false;
                    try { other = inicioPred.verifyApk(new File(getPackageManager().getApplicationInfo("com.android.settings", 0).sourceDir)); } catch (Throwable ignored) { Guard.soft(ignored); }
                    Guard.log("PRUEBA verificar-apk: propio=" + own + " otro=" + other);
                }
                else if ("aviso-inicio".equals(v)) inicioPred.askDefaultHome(null);
                // 2.21: ventanas propias, copia de seguridad
                else if ("diag-reproductor".equals(v)) showPlayerDiag();
                else if ("compat".equals(v)) bienvenida.showCompat();
                else if ("ayuda-bt".equals(v)) bienvenida.btHelp();
                else if ("fecha".equals(v)) pickDate("¿Cuándo fue la última vez?", 0, new LongCb() { public void on(long w) { } });
                else if ("hora".equals(v)) askDarkTime("dark_start", 18 * 60, "Oscuro desde");
                else if ("copia-guardar".equals(v)) copias.backupSave0();
                else if ("copia-restaurar".equals(v)) copias.backupRestore0();
                else if ("copia-prueba".equals(v)) {
                    // ida y vuelta: se guarda una copia, se cambian datos, se restaura y deben volver los de antes
                    prefs.edit().putString("car_name", "Carro de prueba").putFloat("odo_base_km", 12345.5f).putInt("accent", 0xFF2D7FF9).apply();
                    String json = Backup.build(Main.this);
                    File f = Backup.save(Main.this, Backup.primary(), "iGARAGE-backup-prueba.json", json);
                    prefs.edit().putString("car_name", "Otro").putFloat("odo_base_km", 1f).remove("accent").putString("maint", "[]").apply();
                    String err = Backup.apply(Main.this, new String(Backup.readAll(new java.io.FileInputStream(f)), "UTF-8"));
                    boolean ok = err == null && "Carro de prueba".equals(prefs.getString("car_name", "")) && prefs.getFloat("odo_base_km", 0) == 12345.5f
                        && prefs.getInt("accent", 0) == 0xFF2D7FF9 && Backup.apply(Main.this, "{\"app\":\"otra\"}") != null;
                    int found = Backup.find(Main.this).size();
                    Guard.log("PRUEBA copia: ok=" + ok + " error=" + err + " archivo=" + f + " encontradas=" + found + " usb=" + Backup.removable(Main.this));
                    copias.reloadAll();
                }
                else if ("demo-barra".equals(v) && !apps.isEmpty()) {
                    ResolveInfo r = apps.get(0);
                    prefs.edit().putString("dock_2", "fn:music")
                        .putString("dock_3", "app:" + new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString())
                        .putString("dock_3_name", "Mi app").apply();
                    rebuild();
                }
                else if ("nav-demo".equals(v)) {
                    Nav.Route nr = new Nav.Route();
                    nr.pts = new double[]{4.6533, -74.0836, 4.6562, -74.0807, 4.6590, -74.0780, 4.6615, -74.0810};
                    nr.cumDistM = new double[]{0, 455, 895, 1330};
                    nr.totalDistM = 1330; nr.totalDurS = 180;
                    nr.destName = "Parque Simón Bolívar"; nr.destLat = 4.6615; nr.destLon = -74.0810;
                    Nav.Step s0 = new Nav.Step(); s0.lat = 4.6533; s0.lon = -74.0836; s0.icon = 0; s0.distM = 455; s0.street = "Av. Carrera 50"; s0.instruction = "Continúa por Av. Carrera 50";
                    Nav.Step s1 = new Nav.Step(); s1.lat = 4.6562; s1.lon = -74.0807; s1.icon = 6; s1.distM = 440; s1.street = "Calle 53"; s1.instruction = "Gira a la izquierda en Calle 53";
                    Nav.Step s2 = new Nav.Step(); s2.lat = 4.6615; s2.lon = -74.0810; s2.icon = 9; s2.distM = 0; s2.street = ""; s2.instruction = "Llegaste a tu destino";
                    nr.steps.add(s0); nr.steps.add(s1); nr.steps.add(s2);
                    nr.stepPtIdx = new int[]{0, 2, 3};
                    Nav.activate(nr);
                    LiveMapView.headingUp = true;
                    Location l = new Location(LocationManager.GPS_PROVIDER);
                    l.setLatitude(4.6540); l.setLongitude(-74.0829); l.setBearing(45); l.setSpeed(11); l.setTime(System.currentTimeMillis());
                    tarjetas.feedMap(l);
                    tarjetas.updateNavHud();
                }
            } catch (Throwable e) {
                Guard.log("Prueba «" + v + "» falló: " + e);
            }
        }}, 1500);
    }

    @Override
    public void onBackPressed() {
        if (welcome != null) { welcome.skip(); return; }   // 2.38: Atrás salta la bienvenida
        if (youtube.isOpen()) { youtube.close(); return; }
        if (mirageUi.mirageWallOpen()) { mirageUi.closeMirageWall(); return; }   // 2.46: la ventana del fondo de Mirage Glass
        if (videoBig != null && videoCard != null) { tarjetas.videoMode(videoCard, 0); return; }
        if (liveMap != null && liveMap.isExploring()) { liveMap.follow(); return; }
        if (vpanel != null && vpanel.isOpen()) { vpanel.close(); return; }
        if (ppanel != null && ppanel.isOpen()) { if (ppanel.isExpanded()) ppanel.setExpanded(false); else ppanel.close(); return; }
        if (settingsView != null) {
            if (settingsSub != null && settingsCat == C_VEHICLE) { escaner.settingsBack(); return; }
            closeSettings(); return;
        }
        // iX3: con el mapa ampliado, Atrás vuelve a mostrar las tarjetas (después de cerrar lo que esté encima)
        if (Prem.ix3() && cardsUi.restorePanels()) return;
        cajon.closeDrawer(); // es la pantalla de inicio: atrás no la cierra
    }

    /**
     * Protección: si el tamaño de la ventana cambia una y otra vez (barras del sistema que aparecen y desaparecen
     * al pedir pantalla completa), iGARAGE se reconstruiría sin parar. Tras 5 cambios en 6 s deja de pedir
     * pantalla completa y lo anota en el registro de fallos.
     */
    private void sizeStorm(int w, int hh) {
        long now = SystemClock.uptimeMillis();
        if (now - stormStart > 6000) { stormStart = now; stormCount = 0; }
        if (++stormCount >= 5 && !noImmersive) {
            noImmersive = true;
            Guard.log("La ventana cambió de tamaño " + stormCount + " veces en 6 s (último " + w + "x" + hh + "): se desactiva la pantalla completa.");
            try { getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE); } catch (Throwable ignored) { Guard.soft(ignored); }
            try { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }
    private long stormStart;
    int stormCount;
    boolean noImmersive;

    void immersive() {
        if (noImmersive) return;
        // 2.21.1 (PR #26 de wsx79): «Ocultar la barra del sistema» esconde también la barra de navegación (abajo o
        // al costado, como la del Ottocast P3), igual que Waze a pantalla completa; deslizando desde el borde vuelve
        // un momento. Solo desde Android 4.4: antes no existe el modo inmersivo y la barra volvería encima al tocar.
        int nav = SDK >= 19 && prefs != null && prefs.getBoolean("hide_navbar", false)
                ? View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION : 0;
        try {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_FULLSCREEN | nav | 0x00001000 /* IMMERSIVE_STICKY, API 19 */);
        } catch (Exception ignored) { }
        // Android 11+: la barra de navegación y la barra de tareas se esconden (o vuelven) con el método nuevo
        if (SDK >= 30) try { Bars.navigation(getWindow(), nav != 0); } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    /**
     * Corrección del velocímetro (2.21.1, PR #26 de wsx79): «+3» o «-2» en la unidad que se muestra, «+5%» en
     * porcentaje, para que coincida con el tablero (que casi siempre marca un poco más que el GPS). Solo cambia el
     * número que se ve: el kilometraje y los mantenimientos siguen con la distancia real del GPS.
     */
    private float speedFix(float v) {
        if (v < 1) return v;
        String o = prefs.getString("speed_offset", "0").trim();
        try {
            if (o.endsWith("%")) v *= 1f + Float.parseFloat(o.substring(0, o.length() - 1).replace("+", "")) / 100f;
            else v += Float.parseFloat(o.replace("+", ""));
        } catch (NumberFormatException ignored) { }
        return Math.max(0, v);
    }

    static final String[] SPEED_OFFSETS = {"0", "+1", "+2", "+3", "+4", "+5", "+7", "+10", "-1", "-2", "-3",
        "+3%", "+5%", "+7%", "+10%", "-5%"};

    /** Al conectar algo por USB: si aún no se eligió cómo conectar el celular y hay varias opciones, se pregunta. */
    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            if (prefs.getString("conn_app", null) == null && prefs.getString("aa", null) == null && inicioPred.connCandidates().size() > 1 && hasWindowFocus())
                inicioPred.chooseConnection(null);
            else guardUsb();
        }
    };

    private int btPoll, usbTick, themeTick;
    boolean usbWarned;

    /** Apps de espejo de fábrica que se adelantan a Open Headunit al conectar el celular por USB. */
    static final String[] USB_HOGS = {"net.easyconn", "com.carbit", "net.easyconn.carman"};
    static final java.util.HashSet<String> USB_HOG_SET = new java.util.HashSet<String>(java.util.Arrays.asList(USB_HOGS));

    private boolean processRunning(String pkg) {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<android.app.ActivityManager.RunningAppProcessInfo> ps = am.getRunningAppProcesses();
            if (ps == null) return false;
            for (android.app.ActivityManager.RunningAppProcessInfo p : ps)
                if (p.processName != null && (p.processName.equals(pkg) || p.processName.startsWith(pkg + ":"))) return true;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return false;
    }

    /** Si EasyConnection quedó corriendo, la cierra; si vuelve, pide al usuario «Forzar detención». */
    void guardUsb() {
        // Solo se vigila cuando el usuario eligió OTRA app para conectar el celular.
        String chosen = prefs.getString("conn_app", null);
        if (chosen == null && prefs.getString("aa", null) != null) {
            try { chosen = ComponentName.unflattenFromString(prefs.getString("aa", "")).getPackageName(); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        if (chosen == null || USB_HOG_SET.contains(chosen) || prefs.getBoolean("allow_easyconn", false)) return;
        final android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        for (final String pkg : USB_HOGS) {
            if (!installed(pkg) || !processRunning(pkg)) continue;
            // Silencioso: con los datos de EasyConnection borrados, Android Auto funciona aunque siga corriendo.
            try { am.killBackgroundProcesses(pkg); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }

    /** Bluetooth: sigue revisando aunque iGARAGE esté detrás de otra app (Waze, Maps…). */
    private final Runnable btTicker = new Runnable() {
        public void run() {
            if (bt != null) {
                bt.setAutoCreate(btAutoOn());
                bt.connect();
                if (btAutoOn()) trackSource();
                if (bt.isConnected()) bt.poll(btAutoOn());
            }
            checkAaGone(false);
            h.postDelayed(this, 2000);
        }
    };

    private final Runnable ticker = new Runnable() {
        public void run() {
            if (lastFix > 0 && SystemClock.elapsedRealtime() - lastFix > 6000) setGps(false, 0);
            else if (lastFix == 0) setGps(false, 0);
            if (++usbTick % 5 == 0) guardUsb();
            if (bt != null && bt.isConnected() && (++btPoll % 3 == 0 || curTitle == null)) bt.refresh();
            // Android 5+: suena música sin canción y sin permiso → el reproductor lo dice (y se quita solo)
            if (trackTv != null && curTitle == null && curArtist == null && carbonoUi.wantsNotifAccess() != notifHint) exportarBt.renderTrack();
            // permiso dado pero el sistema no conectó el lector (algunas pantallas): pedirlo otra vez cada minuto
            if (SDK >= 24 && usbTick % 30 == 0 && !MediaListener.connected && Modern.notificationAccess(Main.this)) {
                Modern.rebindListener(Main.this);
                if (mediaWatcher != null) mediaWatcher.start();
            }
            updatePlayIcon();
            updateStatusIcons();
            if (++themeTick % 30 == 0) {
                int was = themeKey();
                applyTheme();
                if (was != themeKey()) { applyAccent(); rebuild(); }
                maybeWeather();
            }
            h.postDelayed(this, 2000);
        }
    };

    private final BroadcastReceiver timeReceiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) { updateClock(); }
    };

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            loadApps();
            refreshStates();
        }
    };

    // ───────────────────────── construcción de la UI ─────────────────────────

    private void build(int W, int H) {
        youtube.beforeRebuild();
        build0(W, H);
        escaner.attachVehicle();
        celular.attachPhone();
        try { voz().attach(root); } catch (Throwable e) { Voz.log("botón: " + e); }
    }

    // ───────────────────────── asistente de voz (iGARAGE) ─────────────────────────

    private Voz voz;

    Voz voz() {
        if (voz == null) voz = new Voz(this, new Voz.Car() {
            public void media(int code) { mediaClick(code).onClick(null); }
            public void openMusic() { if (!launchSaved("music_app")) { String p = carbonoUi.firstInstalled(MUSIC_PKGS); if (p != null) launchPkg(p); } }
            public void openNav() { carbonoUi.openNavApp(); }
            public void navigateTo(String d, Voz.Done done) { vozNavigate(d, done); }
            public void searchPlaces(String q, String near, int n, Voz.Done done) { carbonoUi.voiceSearchPlaces(q, near, n, done); }
            public void choosePlace(int n, String mode, Voz.Done done) { carbonoUi.voiceChoosePlace(n, mode, done); }
            public void openSettings() { showSettings(C_VOZ); }
            public String openApp(String name) { return vozOpenApp(name); }
            public String listApps() {
                PackageManager pm = getPackageManager();
                StringBuilder b = new StringBuilder();
                for (ResolveInfo r : apps) { if (b.length() > 0) b.append(", "); b.append(r.loadLabel(pm)); }
                return b.toString();
            }
            public boolean setHomeTheme(String id) {
                if ("none".equals(id)) { carbonoUi.applyPremium(null); closeSettings(); return true; }
                if (!Prem.known(id)) return false;
                carbonoUi.applyPremium(id); closeSettings(); return true;
            }
            public void setColorMode(String m) {
                prefs.edit().putString("theme", "light".equals(m) ? "light" : "system".equals(m) ? "system" : "auto".equals(m) ? "auto" : "dark").apply();
                applyThemeNow(); applyAccent(); rebuild();
            }
            public void setBrightness(int pct) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = Math.max(0.02f, pct / 100f);
                getWindow().setAttributes(lp);
                try { android.provider.Settings.System.putInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, Math.round(pct * 2.55f)); }
                catch (Throwable ignored) { Guard.soft(ignored); }   // sin permiso de ajustes del sistema queda solo para esta pantalla
            }
            public String weather() {
                Weather.Now n = weatherNow;
                if (n == null) return null;
                return Math.round(n.temp) + "°" + n.unit + (n.city != null ? " en " + n.city : "") + ", " + I18n.t(Weather.describe(n.code))
                    + (n.humidity >= 0 ? ", humedad " + n.humidity + "%" : "")
                    + (!Double.isNaN(n.wind) ? ", viento " + Math.round(n.wind) + " " + n.windUnit : "");
            }
            public void stopNav() { if (Nav.active != null) carbonoUi.stopInternalNav(); }
            public void goHome() {
                closeSettings();
                Intent i = new Intent(Main.this, Main.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(i); } catch (Throwable ignored) { Guard.soft(ignored); }
            }
            public boolean playMusic(String q) { return vozPlayMusic(q); }
            public boolean videos(String q) { return vozVideos(q); }
            public boolean openSettingsSection(String n) {
                String k = Voz.norm(n);
                int c = k.contains("asist") || k.contains("assist") || k.contains("voz") || k.contains("voice") ? C_VOZ : k.contains("mant") || k.contains("maint") ? C_MAINT : k.contains("vehic") || k.contains("carro") || k.contains("car") && !k.contains("card") ? C_VEHICLE
                    : k.contains("dock") || k.contains("barra") ? C_DOCK : k.contains("person") || k.contains("estilo") || k.contains("tema") || k.contains("theme") ? C_STYLE
                    : k.contains("apar") || k.contains("look") ? C_LOOK : k.contains("inicio") || k.contains("home") ? C_HOME
                    : k.contains("mapa") || k.contains("map") || k.contains("clima") || k.contains("weather") ? C_MAP : k.contains("music") || k.contains("musi") ? C_MUSIC
                    : k.contains("conex") || k.contains("connect") || k.contains("obd") ? C_CONN
                    : k.contains("sist") || k.contains("system") ? C_SYS : k.contains("acerca") || k.contains("about") ? C_ABOUT : -1;
                if (c < 0) return false;
                showSettings(c);
                return true;
            }
            public String themeTool(String tool, org.json.JSONObject args) throws Exception { return TemaVoz.run(Main.this, tool, args); }
            public String nowPlaying() {
                if (curTitle == null) return null;
                return curTitle + (curArtist != null ? " - " + curArtist : "");
            }
        });
        return voz;
    }

    /** Abre la app instalada cuyo nombre se parece más a lo que se dijo («abre Spotify»). */
    private String vozOpenApp(String name) {
        String want = Voz.norm(name);
        if (want.isEmpty()) return null;
        PackageManager pm = getPackageManager();
        ResolveInfo best = null;
        int bestScore = 0;
        for (ResolveInfo r : apps) {
            String l = Voz.norm(String.valueOf(r.loadLabel(pm)));
            int sc = l.equals(want) ? 100 : l.startsWith(want) ? 80 : l.contains(want) ? 60 : want.contains(l) && l.length() > 2 ? 40 : 0;
            if (sc > bestScore) { bestScore = sc; best = r; }
        }
        if (best == null) return null;
        String label = String.valueOf(best.loadLabel(pm));
        if (youtube.intercept(best.activityInfo.packageName)) return label;
        inicioPred.goHome(best);
        return label;
    }

    /** «Pon música de…»: búsqueda y reproducción en la app de música (Spotify, YouTube Music…). */
    private boolean vozPlayMusic(String q) {
        Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
        i.putExtra(android.app.SearchManager.QUERY, q);
        i.putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String saved = prefs.getString("music_app", null);
        ComponentName cn = saved != null ? ComponentName.unflattenFromString(saved) : null;
        String pkg = cn != null ? cn.getPackageName() : carbonoUi.firstInstalled(MUSIC_PKGS);
        if (pkg != null) {
            i.setPackage(pkg);
            try { startActivity(i); return true; } catch (Throwable ignored) { Guard.soft(ignored); }
            i.setPackage(null);
        }
        try { startActivity(i); return true; } catch (Throwable ignored) { Guard.soft(ignored); }
        try {   // sin app que acepte la búsqueda: YouTube Music en el navegador
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Throwable e) { return false; }
    }

    /** «Muéstrame videos de…»: búsqueda en YouTube; sin búsqueda, el selector de videos del inicio. */
    private boolean vozVideos(String q) {
        if (q == null || q.isEmpty()) {
            if (videoCard != null) { personalizar.pickVideo(videoCard); return true; }
            q = "";
        }
        Intent i = new Intent(Intent.ACTION_SEARCH);
        i.setPackage("com.google.android.youtube");
        i.putExtra("query", q);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); return true; } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Throwable e) { return false; }
    }

    /** «Llévame a…»: abre la app de navegación preferida (Waze o Google Maps) con el destino. */
    private void vozNavigate(String dest, Voz.Done done) {
        // con el mapa de iGARAGE activo, la ruta y las indicaciones van en ese mapa, sin abrir otra app
        if (prefs.getBoolean("map_live", true)) { carbonoUi.voiceNav(dest, done); return; }
        String q = Uri.encode(dest);
        String pref = prefs.getString("nav_app", null);
        ComponentName cn = pref != null && !"internal".equals(pref) ? ComponentName.unflattenFromString(pref) : null;
        String pkg = cn != null ? cn.getPackageName() : carbonoUi.firstInstalled(NAV_PKGS);
        Intent i;
        if ("com.waze".equals(pkg)) i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?q=" + q + "&navigate=yes"));
        else if (pkg != null && pkg.startsWith("com.google.android.apps.maps")) i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + q));
        else i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + q));
        if (pkg != null) i.setPackage(pkg);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); if (done != null) done.done("true: opened the navigation app with " + dest); }
        catch (Throwable e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + q)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                if (done != null) done.done("true: opened the navigation app with " + dest);
            }
            catch (Throwable e2) {
                toast("No encontré una app de navegación");
                if (done != null) done.done("error: no navigation app installed");
            }
        }
    }

    private void build0(int W, int H) {
        root.removeAllViews();
        idleView = null; idleClock = idleDate = idleSpeedTv = null; idleGauge = null;
        // versión de prueba: simular otra pantalla (p. ej. una ancha de 1920x720 en una tablet)
        int sim = getPackageName().endsWith(".debug") ? prefs.getInt("sim_screen", 0) : 0;
        if (sim > 0) {
            float r = SIM_W[sim] / (float) SIM_H[sim];
            int pw = 0, ph = 0;
            if (W / (float) H > r) { pw = (int) ((W - H * r) / 2); W = (int) (H * r); }
            else { ph = (int) ((H - W / r) / 2); H = (int) (W / r); }
            root.setPadding(pw, ph, pw, ph);
            root.setBackgroundColor(Color.BLACK);
            View bg = new View(this);
            bg.setBackgroundColor(BG);
            root.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        } else {
            root.setPadding(0, 0, 0, 0);
            root.setBackgroundColor(BG);
        }
        // Diseño del inicio (Ajustes → Apariencia → Diseño del inicio)
        String dm = prefs.getString("dock_mode", "normal");
        sideDock = "side".equals(dm);
        compactDock = "compact".equals(dm);
        noDock = "none".equals(dm);   // 2.19 (MIGSGx #12): sin barra; el botón Apps va arriba junto al engranaje
        dockCount = Math.max(4, Math.min(10, prefs.getInt("dock_count", 7)));
        int fs = prefs.getInt("font_size", 1);
        FONT = fs == 0 ? 0.9f : fs == 2 ? 1.12f : fs == 3 ? 1.25f : 1f;
        playerLeft = "left".equals(prefs.getString("player_side", "right"));
        showCar = prefs.getBoolean("show_car", true);
        showMap = true;   // «ocultar el mapa» del PR #35 queda para más adelante
        if (Nav.active != null && !"internal".equals(prefs.getString("nav_app", null))) {
            Nav.stop(this);
            LiveMapView.headingUp = prefs.getBoolean("map_heading", false);
        }
        // 2.18: ocultar el reproductor (el mapa gana espacio), la velocidad y el servicio (carros sin GPS) y el aceite
        showPlayer = prefs.getBoolean("show_player", true);
        carSpeed = prefs.getBoolean("car_speed", true);
        oilHome = carSpeed && prefs.getBoolean("oil_home", true);
        // barra lateral: del lado del reproductor (como siempre) o fija a la izquierda / derecha (2.17, Druids07)
        String rs = prefs.getString("rail_side", "auto");
        railLeft = "left".equals(rs) || (!"right".equals(rs) && playerLeft);
        // 2.24: tema premium «Aurora»: su propia distribución (la barra lateral y la compacta no aplican)
        premium = auroraUi.premiumActive();
        Prem.style = premium ? prefs.getString("premium_theme", Aurora.ID) : Aurora.ID;
        applyAccent();   // sin color elegido, el acento es el del tema: aquí ya se sabe cuál es (en onCreate aún no)
        dockLabels = prefs.getBoolean(Ix3.labelKey(), !Prem.ix3());
        mapOnly = premium && Prem.mapOnlyOk() && prefs.getBoolean("prem_map_only", false);   // Cobalto y Faro son fijos: sin «Solo mapa»
        // Faro (2.25): qué tan visible es el mapa sobre el fondo. Auto (por defecto): suave en pantallas de alta
        // resolución y más fuerte en las pantallas sencillas de los radios (lado corto ≤ 720 px y densidad baja)
        int fml = prefs.getInt("faro_mapa", -1);
        if (fml < 0) fml = faroUi.simpleScreen() ? 1 : 0;
        Faro.mapLevel = Math.max(0, Math.min(2, fml));
        if (premium) { sideDock = false; compactDock = false; }
        // Lienzo virtual: 1024x600. Con la barra lateral los botones salen de abajo y el lienzo queda más bajo
        // (1128x460): en pantallas bajas y anchas como 1280x480 todo se ve ~30 % más grande.
        // Diseño (2.22, Jorge Morales): Automático = vertical si la pantalla es al menos 20 % más alta que ancha (como
        // siempre). Las pantallas tipo Tesla con barra de clima de fábrica quedan casi cuadradas: ahí se puede forzar.
        boxW = W; boxH = H;
        // 2.22: Automático pasa a vertical desde 1,05·H (antes 1,2): en pantallas un poco más altas que anchas el diseño
        // horizontal queda chico en el medio (Jorge Morales). Quien ya tenía iGARAGE con una pantalla así se queda en
        // horizontal (se guarda una sola vez); las instalaciones nuevas arrancan en vertical sin tocar Ajustes.
        if (!prefs.getBoolean("layout_mig_222", false)) {
            SharedPreferences.Editor me = prefs.edit().putBoolean("layout_mig_222", true);
            if (prefs.getBoolean("setup_done", false) && !prefs.contains("layout_mode") && H >= W * 1.05f && H < W * 1.2f)
                me.putString("layout_mode", "horizontal");
            me.apply();
        }
        String lmode = prefs.getString("layout_mode", "auto");
        vertical = "vertical".equals(lmode) ? canVertical(W, H) : !"horizontal".equals(lmode) && H >= W * 1.05f;
        if (vertical) sideDock = false;   // en vertical la barra va abajo (la lateral le quitaría ancho al mapa)
        if (premium) sideDock = false;
        // Vertical bajo (2.22, Jorge Morales: Tesla con barra de clima, ~768×880): menos de 900 de alto en el lienzo de
        // 720 de ancho. La barra de botones normal se vuelve compacta para que el mapa tenga espacio. Las verticales de
        // siempre (768×1024 = 960, 1080×1920 = 1280) no cambian.
        shortVertical = vertical && H / (W / 720f) < 900;
        if (shortVertical && !noDock) compactDock = true;
        float dw = 1024 + (sideDock ? RAIL + 8 : 0), dh = sideDock ? 460 : 600;
        s = Math.min(W / dw, H / dh);
        if (vertical) buildVerticalMetrics(W, H);
        else {
        // pantallas más anchas que el lienzo (p. ej. 12,3" 1920x720): el mapa del centro se queda con el espacio extra
        ex = Math.max(0f, W / s - dw);
        if (ex < 24) ex = 0;
        // con la barra lateral en pantallas que no son tan bajas (p. ej. 1024x600) las tarjetas crecen hasta llenar
        // el alto, en vez de dejar franjas vacías arriba y abajo
        if (sideDock && H / s > dh + 1) dh = H / s;
        uiS = Math.min(W / 1024f, H / 600f);
        boardH = dh;
        ox = sideDock && railLeft ? RAIL + 8 : 0;   // la barra lateral, por defecto del lado del reproductor (el del conductor)
        // compacta (2.17, Druids07): más baja que antes (500), con menos espacio arriba y abajo
        dockTop = sideDock ? dh : noDock ? 600 : compactDock ? 512 : 456;
        cardH = sideDock ? dh - 80 : dockTop - 76;
        mapY = rowY = 64;
        mapH = cardH;
        insL = insR = 0;
        }
        if (vertical) dh = boardH;
        if (premium) auroraUi.premiumMetrics(); else layoutColumns();
        getWindow().setBackgroundDrawable(new ColorDrawable(sim > 0 ? Color.BLACK : premium ? Prem.base(LIGHT) : BG));
        if (premium) {
            // fondo con el arco difuminado y el grano (pintado una vez, a media resolución)
            premBg = Prem.background(Math.max(1, W), Math.max(1, H), LIGHT, RED);
            android.graphics.drawable.BitmapDrawable ab = new android.graphics.drawable.BitmapDrawable(getResources(), premBg);
            premBgHolder = sim > 0 && root.getChildCount() > 0 ? root.getChildAt(0) : root;
            premBgHolder.setBackground(ab);
        } else { premBg = null; premBgHolder = null; }
        board = new FrameLayout(this);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams((int) ((dw + ex) * s), (int) (dh * s));
        blp.gravity = Gravity.CENTER;
        root.addView(board, blp);

        if (!sideDock && !noDock && !premium) {
            // franja del dock a todo el ancho (aunque la pantalla no sea 1024x600)
            View dockBg = new View(this);
            dockBg.setBackgroundColor(DOCK);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (H - ((H - dh * s) / 2 + dockTop * s)) + 1);
            dlp.gravity = Gravity.BOTTOM;
            root.addView(dockBg, 0, dlp);
        }

        carbMaintBox = null; carbRpm = null;
        cardsClock = false; cdMaintBox = null; cdPlayerOuter = null; cdPlayerTab = null; cdPosTv = null; cdDurTv = null;
        cdVolTv = null; cdCityTv = null; cdTopWxTv = null; cdWxIc = null; cdMapShadow = null;
        if (cdAnim != null) { cdAnim.cancel(); cdAnim = null; }
        mgClock = false; mgGauge = null; mgStatusTv = null; mgMapCorners = null; mgWinCard = null; mgNavRow = null; mgWxIc = null; mgWxTv = null;
        mgWxDesc = null; mgWxHiLo = null; mgMaintTv = null; mgMaintLeftTv = null; mgMaintIc = null; mgSpeedHead = null;
        if (mgLink != null) { mgLink.removeSurface(); mgLink = null; }
        ckClock = false; ckGauge = null; ckLogo = null; ckRing = null; ckHoleMask = null; ckTap = null; ckDot = null; ckEmpty = null; ckEmptyTv = null;
        ckMapUi = null; ckMaintBox = null; ckWxIc = null; ckWxTv = null; ckCityTv = null;
        if (ckAnim != null) { ckAnim.cancel(); ckAnim = null; }
        if (liveMap != null) liveMap.clearHoleFocus();
        if (premium) auroraUi.buildPremium();
        else {
            buildTop();
            buildCarCard();
            tarjetas.buildAaCard();
            tarjetas.buildAudioCard();
            if (!noDock) barra.buildDock();
        }
        if (!showMap) tarjetas.updateNavHud();
        // vertical con solo la tarjeta del vehículo: flota encima del mapa
        if (!premium && vertical && showCar && !showPlayer && carCard != null) carCard.bringToFront();

        drawer = null;
        settingsView = null;
        updateClock();
        refreshStates();
        updateStatusIcons();
        showWeather();
        if (settingsCat >= 0) showSettings(settingsCat);
    }

    /**
     * Columnas del inicio: tarjeta del vehículo (300), mapa (lo que sobra) y reproductor (248; 300 si no hay tarjeta
     * del vehículo). «Reproductor a la izquierda» las intercambia para dejarlo del lado del conductor.
     */
    /**
     * Medidas del diseño vertical. Lienzo de 720 de ancho (los textos quedan del mismo tamaño físico que en una
     * pantalla horizontal de 9") y tan alto como la pantalla. Se reparten así, de arriba abajo: barra de arriba (64),
     * mapa (lo que sobra), fila de tarjetas y barra de botones.
     */
    /** El diseño vertical cabe si la pantalla es casi cuadrada o más alta que ancha. */
    static boolean canVertical(int W, int H) { return H >= W * 0.95f; }
    int boxW, boxH;
    boolean shortVertical;

    private void buildVerticalMetrics(int W, int H) {
        s = W / 720f;
        float dh = H / s;
        ex = 720 - 1024;   // negativo: lo que va pegado a la derecha se corre hacia adentro
        uiS = s;
        boardH = dh;
        ox = 0;
        float dockH = noDock ? 0 : compactDock ? 88 : 144;
        dockTop = dh - dockH;
        float avail = dockTop - 12 - 64;   // del borde de arriba del mapa al borde de abajo de las tarjetas
        mapY = 64;
        insL = insR = 0;
        if (!showMap) {
            mapH = 0;
            if (showCar && !showPlayer) {
                cardH = Math.min(440, avail);
                rowY = mapY + (avail - cardH) * 0.5f;
            } else {
                cardH = avail;
                rowY = mapY;
            }
        } else if (showCar && showPlayer && shortVertical) {
            // vertical bajo: tarjetas más bajas para que el mapa quede de un tamaño parecido al de ellas
            cardH = Math.max(330, Math.min(360, avail * 0.5f));
            mapH = avail - cardH - 12;
            rowY = mapY + mapH + 12;
        } else if (showCar && showPlayer) {
            // mapa arriba, y debajo el vehículo y el reproductor lado a lado
            cardH = Math.max(380, Math.min(470, avail * 0.38f));
            if (avail - cardH - 12 < 170) cardH = Math.max(300, avail - 12 - 170);
            mapH = avail - cardH - 12;
            rowY = mapY + mapH + 12;
        } else if (showPlayer) {
            // solo el reproductor: una franja ancha debajo del mapa
            cardH = 156;
            mapH = avail - cardH - 12;
            rowY = mapY + mapH + 12;
        } else if (showCar) {
            // solo el vehículo: el mapa ocupa todo y la tarjeta flota en una esquina de abajo
            mapH = avail;
            cardH = Math.min(380, avail - 24);
            rowY = mapY + mapH - 12 - cardH;
            if (playerLeft) insR = 312; else insL = 312;
        } else {
            mapH = avail;
            cardH = 380;
            rowY = mapY;
        }
    }

    private void layoutColumns() {
        if (!showMap) {
            mapX = 16; mapW = 0;
            if (vertical) {
                if (showCar && showPlayer) {
                    audW = 688 - 300 - 12;
                    carX = playerLeft ? 16 + audW + 12 : 16;
                    audX = playerLeft ? 16 : 16 + 300 + 12;
                } else {
                    audW = 688;
                    audX = 16;
                    carX = (720 - 300) * 0.5f;
                }
                return;
            }
            float content = 1024 + ex;
            float x0 = ox + 16;
            if (showCar && showPlayer) {
                float carW = 300;
                audW = Math.max(248, content - 32 - 12 - carW);
                carX = playerLeft ? x0 + audW + 12 : x0;
                audX = playerLeft ? x0 : x0 + carW + 12;
            } else if (showPlayer) {
                audW = content - 32;
                audX = x0;
                carX = x0;
            } else {
                audW = 248;
                audX = x0;
                carX = x0 + Math.max(0, (content - 32 - 300) * 0.5f);
            }
            return;
        }
        if (vertical) {
            mapX = 16;
            mapW = 688;
            if (showCar && showPlayer) {
                audW = 688 - 300 - 12;
                carX = playerLeft ? 16 + audW + 12 : 16;
                audX = playerLeft ? 16 : 16 + 300 + 12;
            } else {
                audW = 688;
                audX = 16;
                carX = playerLeft ? 16 + 688 - 12 - 300 : 16 + 12;
            }
            return;
        }
        float content = 1024 + ex;
        audW = showCar ? 248 : 300;
        float carW = showCar ? 300 : 0;
        float audSlot = showPlayer ? audW : 0;
        float leftW = playerLeft ? audSlot : carW, rightW = playerLeft ? carW : audSlot;
        float x0 = ox + 16;
        mapX = x0 + (leftW > 0 ? leftW + 12 : 0);
        mapW = content - 32 - leftW - rightW - (leftW > 0 ? 12 : 0) - (rightW > 0 ? 12 : 0);
        float rightX = mapX + mapW + 12;
        carX = playerLeft ? rightX : x0;
        audX = playerLeft ? x0 : rightX;
    }

    private void buildTop() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(true);
        timeTv = tv("", 30, TEXT, true);
        dateTv = tv("", 14, MUTED, false);
        dateTv.setPadding((int) (12 * s), 0, 0, 0);
        row.addView(timeTv);
        row.addView(dateTv);
        topSpeedTv = null;
        if (!showCar && carSpeed && !prefs.getBoolean("map_gauge", false)) {
            // sin tarjeta del vehículo, la velocidad se muestra aquí
            topSpeedTv = tv("", 15, TEXT, true);
            topSpeedTv.setPadding((int) (16 * s), 0, 0, 0);
            row.addView(topSpeedTv);
        }
        topOilTv = null;
        topIconName = null;
        if (!showCar && oilHome) {
            // …y también el aceite (toca para abrir su menú), para que no se pierda al ocultar la tarjeta
            topOilTv = tv("", 13, TEXT, true);
            topOilTv.setBackground(round(CIRCLE, 12));
            topOilTv.setPadding((int) (10 * s), (int) (4 * s), (int) (12 * s), (int) (4 * s));
            mant.setTopIcon("water_drop");
            topOilTv.setCompoundDrawablePadding((int) (6 * s));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, -2);
            olp.leftMargin = (int) (14 * s);
            row.addView(topOilTv, olp);
            topOilTv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { mant.badgeMenu(); } });
        }
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(round(CIRCLE, 14));
        pill.setPadding((int) (8 * s), (int) (4 * s), (int) (11 * s), (int) (4 * s));
        FrameLayout pIcBox = new FrameLayout(this);
        pIcBox.setBackground(round(RED, 8));
        topNavIc = new Nav.ManeuverView(this);
        pIcBox.addView(topNavIc, new FrameLayout.LayoutParams(-1, -1));
        pill.addView(pIcBox, new LinearLayout.LayoutParams((int) (22 * s), (int) (22 * s)));
        topNavDistTv = tv("", 13, TEXT, true);
        topNavDistTv.setPadding((int) (7 * s), 0, 0, 0);
        pill.addView(topNavDistTv);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.leftMargin = (int) (12 * s);
        plp.gravity = Gravity.CENTER_VERTICAL;
        pill.setVisibility(View.GONE);
        pill.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { carbonoUi.openNavMenu(); } });
        topNavPill = pill;
        row.addView(pill, plp);
        placeWrap(board, row, ox + 24, 10);

        LinearLayout right = new LinearLayout(this);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        weatherBox = new LinearLayout(this);
        weatherBox.setGravity(Gravity.CENTER_VERTICAL);
        weatherIc = icon("cloud", 20);
        weatherBox.addView(weatherIc, new LinearLayout.LayoutParams((int) (20 * s), (int) (20 * s)));
        weatherTv = tv("", 15, TEXT, true);
        weatherTv.setPadding((int) (6 * s), 0, 0, 0);
        weatherBox.addView(weatherTv);
        weatherCityTv = tv("", 13, MUTED, false);
        weatherCityTv.setPadding((int) (6 * s), 0, (int) (14 * s), 0);
        weatherBox.addView(weatherCityTv);
        View sep = new View(this);
        sep.setBackgroundColor(BTN);
        weatherBox.addView(sep, new LinearLayout.LayoutParams(Math.max(1, (int) s), (int) (18 * s)));
        if (!showCar || vertical) sep.setVisibility(View.GONE);   // sin saludo, sin separador
        if (vertical) {
            // en vertical no caben la ciudad ni el saludo: quedan la hora, la fecha corta, el clima y los íconos
            weatherCityTv.setVisibility(View.GONE);
            if (!showCar) dateTv.setVisibility(View.GONE);
        }
        weatherBox.setVisibility(View.GONE);
        weatherBox.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tarjetas.showWeatherDetail(); } });
        // Íconos de Wi-Fi y Bluetooth (2.17, Reinaldo y Daniel): ver si están activos sin abrir los ajustes
        wifiIc = null;
        btIc = null;
        addCarData(right);
        if (prefs.getBoolean("status_icons", true)) {
            LinearLayout st = new LinearLayout(this);
            st.setGravity(Gravity.CENTER_VERTICAL);
            st.setPadding(0, 0, (int) (8 * s), 0);
            wifiIc = statusIcon(st, "wifi", new Runnable() { public void run() { toggleWifi(); } },
                new Runnable() { public void run() { openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { openSystemSettings(); } }); } });
            btIc = statusIcon(st, "bluetooth", new Runnable() { public void run() { toggleBt(); } },
                new Runnable() { public void run() {
                    if (clwBt) inicioPred.openSlot(1);
                    else openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { inicioPred.openSlot(1); } });
                } });
            right.addView(st);
        }
        right.addView(weatherBox);
        greetTv = tv("", 15, SOFT, false);
        greetTv.setPadding((int) (14 * s), 0, 0, 0);
        right.addView(greetTv);
        // sin la tarjeta del vehículo, la velocidad y el aceite ocupan la barra de arriba: el saludo se oculta
        if (!showCar || vertical) greetTv.setVisibility(View.GONE);
        place(board, right, ox + 400 + ex - (noDock ? 50 : 0), 14, 552, 32);
        // #81 (shaharyarz): la fecha y la velocidad van alineadas por la base del texto de la hora; el clima y el saludo
        // iban centrados en su caja y quedaban ~6 px más altos. Se bajan a la misma línea (con la métrica real de la
        // fuente, así cuadra también con los textos más grandes). Wi-Fi, Bluetooth y el engranaje no se mueven.
        float leftBase = 10 * s - timeTv.getPaint().getFontMetrics().ascent;
        alignToBase(weatherBox, weatherTv, 20 * s, 14 * s, 32 * s, leftBase);
        alignToBase(greetTv, greetTv, 0, 14 * s, 32 * s, leftBase);
        if (noDock) {
            View appsBtn = circleIcon("apps", 40, 22, CIRCLE);
            place(board, appsBtn, ox + 914 + ex, 12, 40, 40);
            appsBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cajon.openDrawer(); } });
        }
        View gear = circleIcon("settings", 40, 22, CIRCLE);
        place(board, gear, ox + 964 + ex, 12, 40, 40);
        gear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openSettings(); }
        });
        greetTv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openSettings(); }
        });
    }

    /**
     * Corre «box» (centrado en una fila de alto rowH que empieza en rowTop) para que la base del texto «t» quede en
     * targetBase. minH = alto mínimo de la caja (p. ej. el de un ícono a su lado).
     */
    private void alignToBase(View box, TextView t, float minH, float rowTop, float rowH, float targetBase) {
        try {
            android.graphics.Paint.FontMetrics fm = t.getPaint().getFontMetrics();
            float th = fm.descent - fm.ascent;
            float bh = Math.max(th, minH);
            float base = rowTop + (rowH - bh) / 2f + (bh - th) / 2f - fm.ascent;
            box.setTranslationY(Math.max(-16 * s, Math.min(16 * s, targetBase - base)));
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    ImageView statusIcon(LinearLayout parent, String name, final Runnable tap, final Runnable hold) {
        FrameLayout f = new FrameLayout(this);
        ImageView iv = icon(name, 20);
        iv.setTag(name);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (20 * s), (int) (20 * s));
        lp.gravity = Gravity.CENTER;
        f.addView(iv, lp);
        parent.addView(f, new LinearLayout.LayoutParams((int) (36 * s), (int) (32 * s)));
        f.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tap.run(); } });
        f.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { hold.run(); return true; } });
        return iv;
    }

    private void setStatusIcon(ImageView iv, int state, String on, String off, String connected) {
        View box = (View) iv.getParent();
        if (state < 0) { box.setVisibility(View.GONE); return; }
        box.setVisibility(View.VISIBLE);
        String name = state == 0 ? off : state == 2 ? connected : on;
        if (!name.equals(iv.getTag())) {
            iv.setImageBitmap(asset("ic/" + name + ".png"));
            iv.setTag(name);
        }
        iv.setAlpha(state == 2 ? 1f : 0.45f);
    }

    /** Arriba: Wi-Fi y Bluetooth (atenuado = encendido sin conexión; tachado = apagado). */
    private void updateStatusIcons() {
        if (wifiIc != null) setStatusIcon(wifiIc, wifiState(), "wifi", "wifi_off", "wifi");
        if (btIc != null) setStatusIcon(btIc, btState(), "bluetooth", "bluetooth_disabled", "bluetooth_connected");
    }

    private final Runnable statusRefresh = new Runnable() { public void run() { updateStatusIcons(); } };

    private android.net.wifi.WifiManager wifiMgr() {
        try { return (android.net.wifi.WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE); }
        catch (Throwable e) { return null; }
    }

    /** -1 sin Wi-Fi, 0 apagado, 1 encendido sin conexión, 2 conectado. */
    private int wifiState() {
        try {
            android.net.wifi.WifiManager wm = wifiMgr();
            if (wm == null) return -1;
            if (!wm.isWifiEnabled()) return 0;
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm != null ? cm.getNetworkInfo(android.net.ConnectivityManager.TYPE_WIFI) : null;
            return ni != null && ni.isConnected() ? 2 : 1;
        } catch (Throwable e) { return -1; }
    }

    /**
     * -1 sin Bluetooth, 0 apagado, 1 encendido sin celular, 2 celular conectado. En pantallas Clinkway el Bluetooth es
     * un módulo aparte de Android: el estado sale de su servicio (nunca «apagado»).
     */
    private int btState() {
        try {
            if (clwBt) {
                Boolean a = bt != null ? bt.a2dp() : null;
                return a != null && a ? 2 : 1;
            }
            android.bluetooth.BluetoothAdapter ad = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
            if (ad == null) return -1;
            if (!ad.isEnabled()) return 0;
            for (int p : new int[]{2 /* A2DP */, 1 /* HEADSET */, 11 /* A2DP_SINK */, 16 /* HEADSET_CLIENT */}) {
                try { if (ad.getProfileConnectionState(p) == android.bluetooth.BluetoothAdapter.STATE_CONNECTED) return 2; }
                catch (Throwable ignored) { Guard.soft(ignored); }
            }
            return 1;
        } catch (Throwable e) { return -1; }
    }

    void toggleWifi() {
        final android.net.wifi.WifiManager wm = wifiMgr();
        if (wm == null) return;
        final boolean on = wm.isWifiEnabled();
        if (on && wifiState() == 2) {
            new TB(this, dlg()).setTitle("¿Apagar el Wi-Fi?")
                .setMessage("La pantalla se queda sin internet (mapa en vivo, clima y actualizaciones).")
                .setPositiveButton("Apagar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { setWifi(wm, false); } })
                .setNegativeButton("Cancelar", null).show();
        } else setWifi(wm, !on);
    }

    private void setWifi(android.net.wifi.WifiManager wm, boolean v) {
        boolean ok = false;
        try { ok = wm.setWifiEnabled(v); } catch (Throwable ignored) { Guard.soft(ignored); }
        if (!ok) {
            toast("Esta pantalla no deja cambiar el Wi-Fi desde otra app: abre sus ajustes");
            openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { openSystemSettings(); } });
        } else toast(v ? "Encendiendo el Wi-Fi…" : "Wi-Fi apagado");
        h.postDelayed(statusRefresh, 800);
        h.postDelayed(statusRefresh, 3000);
    }

    void toggleBt() {
        if (clwBt) { inicioPred.openSlot(1); return; }
        final android.bluetooth.BluetoothAdapter ad;
        try { ad = android.bluetooth.BluetoothAdapter.getDefaultAdapter(); } catch (Throwable e) { return; }
        if (ad == null) return;
        final boolean on = ad.isEnabled();
        if (on && btState() == 2) {
            new TB(this, dlg()).setTitle("¿Apagar el Bluetooth?")
                .setMessage("Se desconecta el celular (música y llamadas).")
                .setPositiveButton("Apagar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { setBt(ad, false); } })
                .setNegativeButton("Cancelar", null).show();
        } else setBt(ad, !on);
    }

    private void setBt(android.bluetooth.BluetoothAdapter ad, boolean v) {
        boolean ok = false;
        try { ok = v ? ad.enable() : ad.disable(); } catch (Throwable ignored) { Guard.soft(ignored); }
        if (!ok) {
            toast("Esta pantalla no deja cambiar el Bluetooth desde otra app: abre sus ajustes");
            openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { inicioPred.openSlot(1); } });
        } else toast(v ? "Encendiendo el Bluetooth…" : "Bluetooth apagado");
        h.postDelayed(statusRefresh, 800);
        h.postDelayed(statusRefresh, 3000);
    }

    /**
     * Abre una pantalla de los Ajustes de Android (Wi-Fi, Bluetooth). En Android 10+, si el launcher de fábrica no
     * muestra los Ajustes de Android, no se abren (lección de la TS10: quedaba todo en negro) y se usa la alternativa.
     */
    void openSettingsPage(String action, Runnable fallback) {
        if (SDK >= 29) {
            boolean aospVisible = false;
            for (ResolveInfo r : apps) if ("com.android.settings".equals(r.activityInfo.packageName)) { aospVisible = true; break; }
            if (!aospVisible) { fallback.run(); return; }
        }
        try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Throwable e) { fallback.run(); }
    }

    private void buildCarCard() {
        final FrameLayout card = card(carX, rowY, 300, cardH, CARD);
        carCard = card;
        // barra de abajo compacta: la foto crece y la velocidad baja; sin velocidad (carros sin GPS) la foto llena el resto
        // 2.20: velocímetro analógico o mixto: el recuadro de la velocidad crece 70 y la foto se achica lo mismo
        final int speedo = carSpeed ? prefs.getInt("speedo", 0) : 0;
        // 2.20.1: el velocímetro analógico ocupa todo el ancho y el mantenimiento va debajo, dentro del arco
        // el recuadro y la foto quedan del tamaño de la 2.20; adentro, velocímetro centrado y barrita de mantenimiento abajo
        final float gx = speedo > 0 ? 70 : 0;
        final float dy = cardH - 380 + (carSpeed ? 0 : 130) - gx;
        carTv = tv(prefs.getString("car_name", "Mi vehículo"), 20, TEXT, true);
        place(card, carTv, 20, 16, 260, 26);
        TextView chip = tv(prefs.getString("car_tag", ""), 11, Color.WHITE, true);
        chipTv = chip;
        chip.setPadding((int) (8 * s), (int) (3 * s), (int) (8 * s), (int) (3 * s));
        chip.setBackground(round(RED, 8));
        chip.setVisibility(prefs.getString("car_tag", "").trim().length() == 0 ? View.GONE : View.VISIBLE);
        placeWrap(card, chip, 20, 46);

        Bitmap photo = CarPhoto.load(this);
        if (photo != null) {
            ImageView car = new ImageView(this);
            // 2.18: una foto con fondo (sin recortar) llena el recuadro con esquinas redondas; la recortada, como siempre
            boolean cutout = false;
            try { cutout = CarPhoto.hasTransparency(photo); } catch (Throwable ignored) { Guard.soft(ignored); }
            if (cutout) car.setImageBitmap(photo);
            else car.setImageBitmap(CarPhoto.cardCrop(photo, (int) (264 * s), (int) ((160 + dy) * s), 16 * s));
            car.setScaleType(ImageView.ScaleType.FIT_CENTER);
            place(card, car, 18, 78, 264, 160 + dy);
            car.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { photoMenu(); return true; }
            });
        } else {
            LinearLayout ph = new LinearLayout(this);
            ph.setOrientation(LinearLayout.VERTICAL);
            ph.setGravity(Gravity.CENTER);
            ph.setBackground(round(INNER, 16));
            ImageView ic = icon("directions_car", 72);
            ic.setAlpha(0.35f);
            ph.addView(ic, new LinearLayout.LayoutParams((int) (72 * s), (int) (72 * s)));
            TextView t = tv("Toca para poner la foto de tu vehículo", 12, MUTED, false);
            t.setSingleLine(false);   // con fuentes anchas (Samsung) se salía por la izquierda
            t.setMaxLines(2);
            t.setGravity(Gravity.CENTER);
            t.setPadding((int) (12 * s), (int) (6 * s), (int) (12 * s), 0);
            ph.addView(t, new LinearLayout.LayoutParams(-1, -2));
            if (152 + dy < 110) t.setVisibility(View.GONE);   // con el velocímetro analógico el recuadro es bajo
            place(card, ph, 18, 82, 264, 152 + dy);
            ph.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { pickPhoto(); }
            });
        }

        FrameLayout box = new FrameLayout(this);
        box.setBackground(round(INNER, 16));
        place(card, box, 12, 250 + dy, 276, 118 + gx);
        if (!carSpeed) box.setVisibility(View.GONE);   // se arma igual: setGps y el kilometraje siguen funcionando

        LinearLayout lbl = new LinearLayout(this);
        lbl.setGravity(Gravity.CENTER_VERTICAL);
        ImageView sp = icon("speed", 16);
        sp.setAlpha(0.6f);
        lbl.addView(sp, new LinearLayout.LayoutParams((int) (16 * s), (int) (16 * s)));
        TextView vl = tv("Velocidad", 13, MUTED, false);
        vl.setPadding((int) (6 * s), 0, 0, 0);
        lbl.addView(vl);
        placeWrap(box, lbl, 16, 12);

        LinearLayout g = new LinearLayout(this);
        g.setGravity(Gravity.CENTER_VERTICAL);
        gpsDot = new View(this);
        gpsDot.setBackground(round(MUTED, 4));
        g.addView(gpsDot, new LinearLayout.LayoutParams((int) (8 * s), (int) (8 * s)));
        gpsTv = tv("GPS", 11, MUTED, false);
        gpsTv.setPadding((int) (6 * s), 0, 0, 0);
        g.addView(gpsTv);
        g.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        place(box, g, 120, 12, 140, 18);

        LinearLayout sv = new LinearLayout(this);
        sv.setBaselineAligned(true);
        speedTv = tv("0", 56, TEXT, true);
        TextView kmh = tv(tarjetas.useMph() ? "mph" : "km/h", 15, MUTED, false);
        kmh.setPadding((int) (8 * s), 0, 0, 0);
        sv.addView(speedTv);
        sv.addView(kmh);
        placeWrap(box, sv, 16, 34);
        carGauge = null;
        if (speedo > 0) {
            lbl.setVisibility(View.GONE);
            sv.setVisibility(View.GONE);
            carGauge = new Gauge(this, s);
            carGauge.setColors(RED, TEXT, SOFT);
            carGauge.setUnit(tarjetas.useMph());
            carGauge.setNumber(speedo == 2);
            // Velocímetro centrado, lo más grande que quepa; debajo (afuera del velocímetro) la barrita del mantenimiento
            float bh = 118 + gx, barH = 32, gaugeH = oilHome ? bh - barH - 8 : bh - 6;
            carGauge.setCompact(true);
            place(box, carGauge, 4, 3, 268, gaugeH);
            g.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            gpsTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, gpsTv.getTextSize() * 10f / 11f);
            box.removeView(g);   // ya estaba puesto: se vuelve a poner en la esquina de arriba a la derecha, fuera del aro
            place(box, g, 178, 4, 90, 16);
            if (oilHome) aceite.buildOilStrip(box, 10, bh - barH - 6, 256, barH);
        }
        if (oilHome && speedo == 0) aceite.buildOilBadge(box, 0, 0);
        if (!oilHome) { oilValTv = null; oilBar = null; oilBarBg = null; oilLblTv = null; oilIc = null; }
        // Oculta: se arma igual (la velocidad y el aceite siguen actualizándose sin fallar) pero no se muestra.
        if (!showCar) board.removeView(card);
        setGps(false, 0);
    }

    // ───────────────────────── recordatorio de cambio de aceite ─────────────────────────
    // iGARAGE no puede leer el odómetro del tablero, así que lo estima: el usuario escribe el kilometraje una vez
    // y iGARAGE le suma la distancia recorrida que mide el GPS. Todo se guarda en km; se muestra en km o millas.

    TextView oilValTv, oilLblTv;
    ImageView oilIc;
    View oilBar, oilBarBg;
    Location odoLast;
    float odoPending;

    // (vive en Aceite.java)

    /** Distancia medida por el GPS (también con iGARAGE detrás de otras apps). */
    final LocationListener odoListener = new LocationListener() {
        public void onLocationChanged(Location l) {
            try { aceite.odoStep(l); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        public void onStatusChanged(String p, int st, Bundle e) { }
        public void onProviderEnabled(String p) { }
        public void onProviderDisabled(String p) { }
    };

    boolean odoRunning;

    /** Aviso en el inicio cuando toca el cambio. «Aún no» lo vuelve a mostrar tras 100 km (60 mi). */
    android.app.Dialog oilDlg;
    static boolean oilLater;

    // (vive en Mantenimiento.java)
    int badgeTask = -1;
    static boolean maintLater;

    interface StrCb { void on(String v); }

    /** Ícono de la píldora de arriba (aceite o el mantenimiento que se esté mostrando). */
    String topIconName;

    interface NumCb { void on(float v); }

    interface TimeCb { void on(long n, char unit); }

    /** Video en lugar del mapa («center_card» = «video»), o null. */
    VideoCard videoCard;

    /** Pruebas (solo iGARAGE Prueba): velocidad fija para el video y el mapa («video-vel:»). */
    boolean testKmhOn;
    float testKmh = Float.NaN;

    // (vive en TarjetasInicio.java)

    /**
     * Tamaños del video dentro de iGARAGE: 0 en su tarjeta, 1 «Solo video» (como el «Solo mapa» de Aurora, en todos los
     * temas: ocupa el inicio entre la hora y el dock, con el fondo del tema) y 2 pantalla completa. La tarjeta se mueve a
     * una capa y vuelve a su lugar; el video sigue desde el mismo segundo.
     */
    FrameLayout videoBig;

    /** «Mapa y video» (2.35): el carrusel de la tarjeta del centro, o null con «Mapa». */
    CenterPager centerPager;
    /** Carbono: la caja del reproductor y el clima flotantes (se esconde en el video y al explorar el mapa). */
    FrameLayout carbOvLive;

    /** Pruebas: «calle-demo:texto» fija el nombre de la calle (las lecturas del GPS no lo cambian hasta «calle-demo:»). */
    boolean roadDemo;

    // (vive en BarraInferior.java)
    /** Funciones que puede tener un botón: id, nombre, ícono. */
    static final String[][] DOCK_FNS = {
        {"radio", "Radio", "radio"}, {"bt", "Bluetooth", "bluetooth"}, {"cam", "Cámara", "photo_camera"},
        {"music", "Música", "music_note"}, {"nav", "Navegación", "map"}, {"aa", "Android Auto", "navigation"},
        {"carplay", "CarPlay", "phone_iphone"}, {"web", "Navegador web", "public"}, {"files", "Archivos", "folder"},
        {"nav_home", "Ir a Casa", "location_on"}, {"nav_work", "Ir a Trabajo", "directions_car"},
        {"obd", "Vehículo (OBD-II)", "car_repair"}, {"phone", "Celular", "phone_android"},
        {"settings", "Ajustes", "settings"}, {"apps", "Apps", "apps"},
    };

    // ───────────────────────── tema premium «Aurora» (2.24, Bloque 14, fase 2) ─────────────────────────
    // Otra distribución del inicio: barra de arriba, cabecera con la hora grande y tres tarjetas translúcidas (música,
    // vehículo y clima), el mapa a lo ancho y la barra de apps tipo píldora con íconos sin círculos. «Solo mapa» oculta
    // la cabecera y el mapa crece hasta arriba. Usa los mismos campos que el inicio de siempre (timeTv, trackTv,
    // speedTv, oil…, panelWx…), así que el reloj, la música, el GPS, los mantenimientos y el clima se actualizan con el
    // código de siempre. Sin controles de aire acondicionado: iGARAGE no los maneja.

    boolean premium, mapOnly;
    float premHeadY = 60, premHeadH, premPillH;
    /** Pantallas muy anchas y bajas (1280×480, 1920×720): hora y tarjetas en una columna a la izquierda y el mapa
     *  a la derecha con todo el alto; con la cabecera arriba el mapa quedaba como una franja. */
    boolean premWide;
    float premColW;
    View mapCardView;
    FrameLayout mapClipView;
    View premTopRow;
    Bitmap premBg;
    View premBgHolder;
    /** Hora y tarjetas de la cabecera: se animan al entrar y salir de «Solo mapa». */
    final List<View> premHeadViews = new ArrayList<View>();

    // (vive en AuroraUi.java)

    /** Solo para las capturas promocionales (gancho «foto-vacia:1»). */
    static boolean emptyPhotoSlot;

    // ───────────────────────── tema premium «Cobalto» (2.24) ─────────────────────────
    // Horizontal: temperatura arriba del mapa; el mapa se difumina hasta la tarjeta del reproductor; reproductor con la
    // carátula redonda; vehículo con el velocímetro arriba, el auto en el medio y el mantenimiento abajo. Vertical: el
    // mapa arriba (se difumina hacia las tarjetas) y reproductor y vehículo lado a lado. Reusa la barra de arriba, la
    // barra de apps, «Solo mapa» y las transiciones de Aurora.

    float cobTempH, cobColW, cobCardsY, cobCardsH;

    // (vive en FaroUi.java)
    FaroGauge faroGauge;
    Faro.Timeline faroBar;
    Faro.Icon faroWxIc;
    TextView faroCityTv, faroTempTv, faroHiLoTv, faroDescTv, faroRainTv, faroHumTv, faroPillTv;
    LinearLayout faroHours, faroRainBox, faroHumBox;
    FrameLayout faroMaintBox;
    float faroMaintW, faroMaintH, faroHoursW;
    Faro.Icon faroPillIc;

    // (vive en CardsUi.java)
    float cdTopH, cdRailX, cdRailW, cdBodyX, cdBodyY, cdBodyW, cdBodyH, cdDockX, cdDockY, cdDockW, cdDockH,
        cdPlX, cdPlW, cdClkX, cdClkY, cdClkW, cdClkH, cdWxX, cdWxY, cdWxW, cdWxH, cdMtX, cdMtY, cdMtW, cdMtH;
    boolean cdPlayerOpen, cardsClock;
    FrameLayout cdPlayerOuter, cdMaintBox;
    View cdPlayerTab;
    Cards.MapShadow cdMapShadow;
    android.animation.ValueAnimator cdAnim;
    TextView cdPosTv, cdDurTv, cdVolTv, cdCityTv, cdTopWxTv, cdWxDay, cdWxTemp, cdWxDesc;
    Faro.Icon cdTopWxIc, cdWxIc;
    LinearLayout cdWxDays, cdTopWx;

    void launchComponent(String comp) {
        ComponentName yc = ComponentName.unflattenFromString(comp);
        if (yc != null && youtube.intercept(yc.getPackageName())) return;
        try {
            Intent it = new Intent(Intent.ACTION_MAIN);
            it.addCategory(Intent.CATEGORY_LAUNCHER);
            it.setComponent(ComponentName.unflattenFromString(comp));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(it);
        } catch (Throwable e) {
            toast("No se pudo abrir la app. Déjala presionada para elegir otra.");
        }
    }

    // ───────────────────────── tema premium «Mirage Glass» (2.46, Bloque 32) ─────────────────────────
    // Tarjetas de vidrio sobre el fondo de pantalla elegido. La ventana del celular (iGarage Connect) va a la izquierda de
    // fábrica (o a la derecha) y sin celular muestra el mapa en vivo. Celular en vertical o sin celular: la ventana alta
    // y, al lado, hora + clima arriba, velocímetro + reproductor en el medio y la barra de apps abajo. Celular en
    // horizontal: la ventana se ensancha arriba y el reproductor y las apps pasan a una fila abajo. Cuando el celular
    // gira o se conecta/desconecta, el inicio se rearma con la forma nueva (onLinkChanged).

    boolean mgClock;
    Mirage.Speed mgGauge;
    LinkView mgLink;
    Mirage.Card mgWinCard;
    Mirage.Corners mgMapCorners;
    TextView mgStatusTv, mgSpeedHead, mgWxTv, mgWxDesc, mgWxHiLo, mgMaintTv, mgMaintLeftTv;
    Faro.Icon mgWxIc;
    ImageView mgMaintIc;
    LinearLayout mgNavRow;
    /** Forma con la que se armó el inicio: «i» sin celular, «v» celular en vertical, «h» en horizontal. */
    String mgShape = "";

    // (vive en CockpitUi.java)
    boolean ckPlayerLeft = true, ckWide, ckClock;
    float ckTopH, ckRailX, ckRailY, ckRailW, ckRailH, ckDockX, ckDockY, ckDockW, ckDockH,
        ckBodyX, ckBodyY, ckBodyW, ckBodyH, ckPX, ckPY, ckPW, ckPH, ckIns,
        ckPlX, ckPlY, ckPlW, ckPlH, ckMtX, ckMtY, ckMtW, ckMtH;
    Cockpit.Gauge ckGauge;
    Cockpit.Logo ckLogo;
    Cockpit.Ring ckRing;
    Cockpit.Mask ckHoleMask;
    View ckTap, ckDot;
    /** Sport Cockpit: lo que se ve en el círculo del mapa mientras no hay posición (ícono y estado del GPS). */
    LinearLayout ckEmpty;
    TextView ckEmptyTv;
    /** Faro, Carbono y las tarjetas (tema propio): lo mismo en el centro del mapa mientras no hay posición. */
    LinearLayout mapEmpty;
    TextView mapEmptyTv;
    FrameLayout ckMapUi, ckMaintBox;
    Faro.Icon ckWxIc;
    TextView ckWxTv, ckCityTv;
    android.animation.ValueAnimator ckAnim;

    // ───────────────────────── tema premium «Carbono» (2.33) ─────────────────────────
    // Horizontal: barra de arriba (Wi-Fi/Bluetooth, Android Auto y CarPlay, hora y fecha, Ajustes); barra de apps vertical
    // tipo píldora a la izquierda; tarjeta del vehículo (velocímetro grande, el carro y los dos mantenimientos más
    // cercanos); el mapa en su tarjeta con el reproductor y el clima flotando abajo. Vertical: el vehículo arriba (aro,
    // mantenimientos y carro en tres columnas), el mapa, reproductor + clima en una fila y la barra abajo. Reusa las
    // piezas de Faro (tarjeta, velocímetro, buscador del mapa, línea de tiempo, clima) con los colores de Carbono.

    float cbTopH, cbDockX, cbDockY, cbDockW, cbDockH, cbVX, cbVY, cbVW, cbVH, cbOvY, cbOvH, cbPlX, cbPlW, cbWxX, cbWxW;
    FrameLayout carbMaintBox;

    // (vive en CarbonoUi.java)
    /** [0] mostrar, [1] esconder el reproductor y el clima de Carbono. */
    Runnable[] carbSetOpen;
    /** Íconos de las horas del clima (Faro: 22 y 8 de aire; Carbono: más chicos para caber en la tarjeta flotante). */
    float faroHrIc = 22, faroHrGap = 8;

    /** iGARAGE: versión del tema propio que se ve ahora (Custom.rev sube con cada tema guardado). */
    int customRev;

    interface TargetCb { void on(String target); }

    // ── apps preferidas ──

    static final String[] MUSIC_PKGS = {"com.spotify.music", "in.krosbits.musicolet", "com.google.android.apps.youtube.music",
        "com.maxrave.simpmusic", "com.maxmpz.audioplayer", "org.videolan.vlc", "deezer.android.app", "com.amazon.mp3",
        "com.apple.android.music", "com.soundcloud.android", "com.google.android.youtube", "com.aspiro.tidal", "com.zionhuang.music",
        "it.vfsfitvnm.vimusic", "app.vitune.android", "com.kapp.youtube.final"};
    static final String[] NAV_PKGS = {"com.waze", "com.google.android.apps.maps", "com.google.android.apps.mapslite", "com.sygic.aura",
        "net.osmand", "net.osmand.plus", "app.organicmaps", "com.mapswithme.maps.pro", "com.here.app.maps", "ru.yandex.yandexnavi",
        "com.huawei.maps.app", "cz.seznam.mapy", "com.tomtom.gplay.navapp", "com.navitel", "com.magicearth.app"};

    /** Toca el reproductor: la app de música elegida; si no hay, la de la fuente que suena. */
    boolean notifHint;

    boolean launchComponent(ComponentName cn) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(cn);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            return true;
        } catch (Throwable e) { return false; }
    }

    // ───────────────────────── helpers de UI ─────────────────────────

    TextView tv(String t, float size, int color, boolean medium) {
        TextView v = new TextView(this);
        v.setText(I18n.t(t));
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s * FONT);
        v.setIncludeFontPadding(false);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        if (Custom.fontOn()) {   // 1.12.13: la letra del tema propio (familia, peso y tamaño)
            v.setTypeface(Custom.typeface(medium));
            v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s * FONT * Custom.fontScale);
        }
        return v;
    }

    GradientDrawable round(int color, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(r * s);
        return d;
    }

    /**
     * Texto de una línea que achica la letra (hasta minFrac del tamaño de ahora) cuando no cabe a lo ancho, en vez de
     * cortarse con «…»; si ni así cabe, recién se corta. Vuelve al tamaño normal cuando el texto vuelve a caber.
     */
    static void fitText(final TextView v, final float minFrac) {
        final float base = v.getTextSize();
        final Runnable[] chk = new Runnable[1];
        final Runnable fit = new Runnable() { public void run() {
            int avail = v.getWidth() - v.getCompoundPaddingLeft() - v.getCompoundPaddingRight();
            CharSequence t = v.getText();
            if (avail <= 0 || t == null) return;
            android.graphics.Paint pp = new android.graphics.Paint(v.getPaint());
            pp.setTextSize(base);
            float w = pp.measureText(t, 0, t.length());
            float sz = w <= avail ? base : Math.max(base * minFrac, base * avail / w * 0.98f);
            if (Math.abs(v.getTextSize() - sz) > 0.5f) v.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz);
            if (sz < base) v.postDelayed(chk[0], 80);   // la medida exacta del TextView puede ser algo más ancha: confirmar
        } };
        // si después de achicarla todavía sale «…», un poco más (hasta el mínimo)
        chk[0] = new Runnable() { public void run() {
            android.text.Layout lay = v.getLayout();
            float min = base * minFrac;
            if (lay == null || lay.getLineCount() == 0 || lay.getEllipsisCount(0) == 0 || v.getTextSize() <= min + 0.5f) return;
            v.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(min, v.getTextSize() * 0.95f));
            v.postDelayed(this, 80);   // tras el nuevo layout
        } };
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View x, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l != or - ol) v.post(fit);
            }
        });
        v.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { v.post(fit); }
        });
    }

    void place(ViewGroup parent, View v, float x, float y, float w, float hh) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (w * s), (int) (hh * s));
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = (int) (x * s);
        lp.topMargin = (int) (y * s);
        parent.addView(v, lp);
    }

    void placeWrap(ViewGroup parent, View v, float x, float y) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = (int) (x * s);
        lp.topMargin = (int) (y * s);
        parent.addView(v, lp);
    }

    FrameLayout card(float x, float y, float w, float hh, int color) {
        FrameLayout c = new FrameLayout(this);
        c.setBackground(round(color, 20));
        place(board, c, x, y, w, hh);
        return c;
    }

    ImageView icon(String name, float size) {
        ImageView v = new ImageView(this);
        v.setImageBitmap(asset("ic/" + name + ".png"));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (ICON != 0xFFFFFFFF) v.setColorFilter(ICON);
        return v;
    }

    FrameLayout circleIcon(String name, float d, float ic, int color) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        f.setBackground(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (ic * s), (int) (ic * s));
        lp.gravity = Gravity.CENTER;
        ImageView iv = icon(name, ic);
        if (color == RED) iv.clearColorFilter();
        f.addView(iv, lp);
        return f;
    }

    Bitmap asset(String path) {
        Bitmap b = iconCache.get(path);
        if (b != null) return b;
        try {
            InputStream in = getAssets().open(path);
            b = BitmapFactory.decodeStream(in);
            in.close();
            iconCache.put(path, b);
        } catch (Exception e) {
            b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        }
        return b;
    }

    void toast(String m) {
        Toast.makeText(this, I18n.t(m), Toast.LENGTH_LONG).show();
    }

    // ───────────────────────── reloj, GPS, audio ─────────────────────────

    void updateClock() {
        updateIdleClock();
        if (timeTv == null) return;
        Date now = new Date();
        String fmt = prefs.getString("clock", "auto");
        boolean h24 = "24".equals(fmt) || ("auto".equals(fmt) && android.text.format.DateFormat.is24HourFormat(this));
        timeTv.setText(I18n.sdf(h24 ? "HH:mm" : "h:mm a").format(now));
        if ((cardsClock || ckClock || mgClock) && !h24) {
            // Premium Cards: la hora llena la tarjeta; «a. m.»/«PM» en pequeño para que quepa (Sport Cockpit: un poco)
            String tt = timeTv.getText().toString();
            int sp = tt.indexOf(' ');
            if (sp > 0) {
                android.text.SpannableString ss = new android.text.SpannableString(tt);
                ss.setSpan(new android.text.style.RelativeSizeSpan(cardsClock ? 0.34f : mgClock ? 0.37f : 0.75f), sp, tt.length(), 0);
                timeTv.setText(ss);
            }
        }
        String d = I18n.sdf(ckClock || mgClock || (vertical && !(premium && !mapOnly)) ? "EEE d MMM" : I18n.datePattern()).format(now);
        dateTv.setText(d.substring(0, 1).toUpperCase(I18n.loc) + d.substring(1));
        greetTv.setText(greetingText());
    }

    /** «Buenos días/Buenas tardes/Buenas noches, <nombre>» en el idioma del launcher (inicio y bienvenida). */
    String greetingText() {
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String saludo = I18n.t(hr >= 5 && hr < 12 ? "Buenos días" : (hr >= 12 && hr < 19 ? "Buenas tardes" : "Buenas noches"));
        String nombre = prefs.getString("user_name", "").trim();
        return nombre.length() > 0 ? saludo + ", " + nombre : saludo;
    }

    /**
     * Ubicación simulada (proveedor de prueba, p. ej. un recorrido de prueba por adb) que llega sin velocidad ni rumbo:
     * se calculan con la anterior para que el velocímetro la muestre y, navegando, el mapa gire según la marcha con
     * la flecha fija. Las del GPS real (que ya traen velocidad y rumbo) no se tocan.
     */
    private Location simPrev;
    @SuppressWarnings("deprecation")
    private void simSpeed(Location l) {
        if (android.os.Build.VERSION.SDK_INT < 18 || (l.hasSpeed() && l.hasBearing()) || !l.isFromMockProvider()) { simPrev = null; return; }
        Location p = simPrev;
        simPrev = new Location(l);
        if (p == null) return;
        long dt = l.getTime() - p.getTime();
        if (dt <= 0 || dt > 10000) return;
        float m = p.distanceTo(l), v = m / (dt / 1000f);
        if (v >= 70) return;   // más de 250 km/h es un salto de la prueba, no movimiento
        if (!l.hasSpeed()) l.setSpeed(v);
        if (!l.hasBearing() && m > 3) l.setBearing((p.bearingTo(l) + 360f) % 360f);
    }

    /** Último punto del GPS y último rumbo en marcha (grados; NaN = aún sin moverse): campos de la barra iX3. */
    volatile Location lastGps;
    volatile float heading = Float.NaN;

    private final LocationListener gpsListener = new LocationListener() {
        public void onLocationChanged(Location l) {
            if (!TarjetasInicio.validLoc(l)) return;   // 0,0 sin señal (#37): cuenta como «sin GPS»
            simSpeed(l);
            lastGps = l;
            if (l.hasBearing() && l.hasSpeed() && l.getSpeed() > 1.5f) heading = l.getBearing();   // parado, el rumbo del GPS no vale
            lastFix = SystemClock.elapsedRealtime();
            lastFixAny = lastFix;
            setGps(true, l.hasSpeed() ? l.getSpeed() * 3.6f : 0);
            tarjetas.feedMap(l);
            sunSpot(l.getLatitude(), l.getLongitude());
            tarjetas.saveLoc(l);
        }
        public void onStatusChanged(String p, int st, Bundle e) { }
        public void onProviderEnabled(String p) { }
        public void onProviderDisabled(String p) { setGps(false, 0); }
    };

    /** Ubicación por red (WiFi/datos): solo para ubicar el mapa mientras llega el GPS. */
    private final LocationListener netListener = new LocationListener() {
        public void onLocationChanged(Location l) { if (lastFix == 0 && TarjetasInicio.validLoc(l)) tarjetas.feedMap(l); }
        public void onStatusChanged(String p, int st, Bundle e) { }
        public void onProviderEnabled(String p) { }
        public void onProviderDisabled(String p) { }
    };

    /** Última ubicación conocida para el clima mientras llega el GPS. */
    // Lint (MissingPermission): sin permiso de ubicación Android lanza SecurityException, que se atrapa abajo
    @android.annotation.SuppressLint("MissingPermission")
    private void seedWeatherLoc() {
        try {
            Location ll = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (!TarjetasInicio.validLoc(ll)) ll = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (!TarjetasInicio.validLoc(ll)) ll = tarjetas.savedLoc();
            if (TarjetasInicio.validLoc(ll)) { wLat = ll.getLatitude(); wLon = ll.getLongitude(); }
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    // Lint (MissingPermission): sin permiso de ubicación la SecurityException se atrapa y el GPS queda apagado
    @android.annotation.SuppressLint("MissingPermission")
    private void startGps() {
        if (gpsStartAt == 0) gpsStartAt = SystemClock.elapsedRealtime();
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, gpsListener);
            try { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10000, 0, netListener); } catch (Throwable ignored) { Guard.soft(ignored); }
        } catch (Exception e) {
            setGps(false, 0);
        }
    }

    private void stopGps() {
        try { lm.removeUpdates(gpsListener); } catch (Exception ignored) { }
        try { lm.removeUpdates(netListener); } catch (Exception ignored) { }
    }

    float lastKmh;
    boolean lastOk;

    void setGps(boolean ok, float kmh) {
        lastKmh = kmh;
        lastOk = ok;
        if (!ok && speedTv != null) lastFix = 0;
        showSpeed();
    }

    /**
     * 2.29: con el escáner OBD-II conectado, el velocímetro del inicio usa la velocidad del carro (más exacta y sin el
     * retraso del GPS, también en túneles). Sin datos frescos del escáner (menos de 3 s) vuelve solo al GPS.
     * El auto simulado no cuenta, para no mostrar una velocidad falsa (salvo en iGARAGE Prueba con «obd-vel-demo:1»).
     * Devuelve km/h o NaN.
     */
    private float obdKmh() {
        if (!escaner.obdOn() || !prefs.getBoolean("obd_speed", true) || Obd.status != Obd.LIVE || !Obd.SPEED.has()) return Float.NaN;
        if (SystemClock.elapsedRealtime() - Obd.SPEED.at > 3000) return Float.NaN;
        if (aceite.obdDemoAddr()) return Float.NaN;
        return Obd.SPEED.value;
    }
    boolean obdSpeedDemo;
    private boolean speedFromObd;

    /** Revoluciones en digital de la tarjeta del vehículo de Carbono (null en los demás temas). */
    Carbono.Rpm carbRpm;

    /** RPM del escáner para el cuentarrevoluciones junto al velocímetro; NaN si está apagado o no hay lectura reciente. */
    private float obdRpm() {
        if (!prefs.getBoolean("speedo_rpm", false) || !escaner.obdOn() || Obd.status != Obd.LIVE || !Obd.RPM.has()) return Float.NaN;
        if (SystemClock.elapsedRealtime() - Obd.RPM.at > 3000) return Float.NaN;
        if (aceite.obdDemoAddr()) return Float.NaN;   // el auto simulado no cuenta, igual que la velocidad
        return Obd.RPM.value;
    }

    void showRpm() {
        float r = obdRpm();
        if (carGauge != null) carGauge.setRpm(r);
        if (mapGauge != null) mapGauge.setRpm(r);
        if (faroGauge != null) faroGauge.setRpm(r);
        if (ckGauge != null) ckGauge.setRpm(r);
        if (mgGauge != null) mgGauge.setRpm(r);
        if (carbRpm != null) carbRpm.set(r);
    }

    void showSpeed() {
        float ob = obdKmh();
        boolean fromObd = !Float.isNaN(ob);
        speedFromObd = fromObd;
        boolean ok = fromObd || lastOk;
        float kmh = fromObd ? ob : lastKmh;
        float conv = tarjetas.useMph() ? kmh * 0.621371f : kmh;
        if (!fromObd) conv = speedFix(conv);      // la corrección del velocímetro es para el GPS
        if (idleView != null) {
            float iv = conv;
            if (idleSpeedTv != null) idleSpeedTv.setText(ok ? String.valueOf(Math.round(kmh < 2 ? 0 : iv)) : "--");
            if (idleGauge != null) idleGauge.setSpeed(kmh < 2 ? 0 : iv, ok);
        }
        if (ppanel != null) ppanel.setSpeed(kmh < 2 ? 0 : conv, ok);
        if (speedTv == null) return;
        float v = conv;
        speedTv.setText(ok ? String.valueOf(Math.round(kmh < 2 ? 0 : v)) : "--");
        if (carGauge != null) carGauge.setSpeed(kmh < 2 ? 0 : v, ok);
        if (mapGauge != null) mapGauge.setSpeed(kmh < 2 ? 0 : v, ok);
        if (faroGauge != null) {
            faroGauge.setSpeed(kmh < 2 ? 0 : v, ok);
            int lim = Nav.active != null && Nav.curSpeedLimitKmh > 0
                ? (tarjetas.useMph() ? Math.max(5, (int) (Math.round((Nav.curSpeedLimitKmh / 1.60934) / 5.0) * 5)) : Nav.curSpeedLimitKmh) : 0;
            faroGauge.setLimit(lim);
        }
        if (mgGauge != null) mgGauge.setSpeed(kmh < 2 ? 0 : v, ok);
        if (mgSpeedHead != null) mgSpeedHead.setText(I18n.t("Velocidad") + " · " + (fromObd ? "OBD" : "GPS"));
        if (ckGauge != null) {
            ckGauge.setSpeed(kmh < 2 ? 0 : v, ok);
            ckGauge.setLimit(Nav.active != null && Nav.curSpeedLimitKmh > 0
                ? (tarjetas.useMph() ? Math.max(5, (int) (Math.round((Nav.curSpeedLimitKmh / 1.60934) / 5.0) * 5)) : Nav.curSpeedLimitKmh) : 0);
        }
        if (topSpeedTv != null) topSpeedTv.setText((ok ? String.valueOf(Math.round(kmh < 2 ? 0 : v)) : "--") + " " + (tarjetas.useMph() ? "mph" : "km/h"));
        int gs = ok ? 0 : tarjetas.gpsState();
        gpsTv.setText(fromObd ? "OBD" : ok ? "GPS" : I18n.t(gs == 1 ? "Sin permiso" : gs == 2 ? "GPS apagado" : "Buscando GPS"));
        gpsDot.setBackground(round(ok ? 0xFF3DDC84 : MUTED, 4));
        tarjetas.updateMapTag();
    }

    View.OnClickListener mediaClick(final int code) {
        return new View.OnClickListener() {
            public void onClick(View v) {
                int which = code == KeyEvent.KEYCODE_MEDIA_NEXT ? 1 : code == KeyEvent.KEYCODE_MEDIA_PREVIOUS ? -1 : 0;
                boolean done = false;

                if (mediaWatcher != null && "ms".equals(curOrigin)) {
                    try { done = mediaWatcher.command(which); } catch (Throwable ignored) { Guard.soft(ignored); }
                }
                if (!done && which == 0) done = startMusicApp();
                if (!done && !sendBtCommand(code)) sendMediaKey(code);
                h.postDelayed(new Runnable() { public void run() { updatePlayIcon(); } }, 600);
            }
        };
    }

    /**
     * ▶ sin nada sonando ni ninguna app de música activa (Android 5+, issue #2): le pide reproducir a la app de música
     * preferida con su receptor de teclas multimedia y, si en 2,5 s no suena nada, la abre. En Android 4 no se usa:
     * ahí ▶ es lo que pasa el sonido de la radio al Bluetooth.
     */
    private boolean startMusicApp() {
        if (SDK < 21 || "Bluetooth".equals(curSource) || "Android Auto".equals(curSource)) return false;
        if (mediaWatcher != null && mediaWatcher.hasSession()) return false;
        final AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am.isMusicActive()) return false;
        // 2.30 (#50): con Android Auto o CarPlay conectado la música viene del celular; arrancar la app de la pantalla
        // hacía sonar dos canciones a la vez. ▶ queda como tecla multimedia normal.
        if (projectionActive()) { BtBridge.log("▶ no abre la app de música: Android Auto / CarPlay conectado"); return false; }
        String saved = prefs.getString("music_app", null);
        ComponentName cn = saved != null ? ComponentName.unflattenFromString(saved) : null;
        final String pkg = cn != null ? cn.getPackageName() : carbonoUi.firstInstalled(MUSIC_PKGS);
        if (pkg == null) return false;
        long t = SystemClock.uptimeMillis();
        for (int a : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON);
            i.setPackage(pkg);
            i.putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(t, t, a, KeyEvent.KEYCODE_MEDIA_PLAY, 0));
            try { sendBroadcast(i); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        h.postDelayed(new Runnable() { public void run() {
            if (am.isMusicActive()) return;
            if (!launchSaved("music_app")) launchPkg(pkg);
        }}, 2500);
        return true;
    }

    /**
     * Android Auto o CarPlay sonando: Open Headunit vivo, celular por USB en modo Android Auto, o una app de proyección
     * (ZLink, AutoKit…) con notificación multimedia. Una app de proyección solo abierta, esperando el celular, no cuenta.
     */
    boolean projectionActive() {
        try {
            if (aaRunning()) return true;
            if (aaUsbState() == 1) return true;
            return !Projection.media.isEmpty();
        } catch (Throwable e) {
            return false;
        }
    }

    /** Si suena Bluetooth, controla directamente la app Bluetooth de fábrica (com.clw.btmusic). */
    private boolean sendBtCommand(int code) {
        if (!"Bluetooth".equals(curSource)) return false;
        if (bt != null && bt.command(code == KeyEvent.KEYCODE_MEDIA_NEXT ? 1 : code == KeyEvent.KEYCODE_MEDIA_PREVIOUS ? -1 : 0)) {
            h.postDelayed(new Runnable() { public void run() { if (bt != null) bt.refresh(); } }, 700);
            return true;
        }
        // 2.47: pantallas TW / Topway (com.tw.bt): por el servicio de comandos del equipo
        if (Tw.present && Tw.command(this, code == KeyEvent.KEYCODE_MEDIA_NEXT ? 1 : code == KeyEvent.KEYCODE_MEDIA_PREVIOUS ? -1 : 0)) return true;
        if (!clwBt) return false; // sin la app de Clinkway (issue #30)
        String a = code == KeyEvent.KEYCODE_MEDIA_NEXT ? "com.clw.btmusic.next"
                : code == KeyEvent.KEYCODE_MEDIA_PREVIOUS ? "com.clw.btmusic.previous" : "com.clw.btmusic.togglepause";
        try {
            Intent i = new Intent(a);
            i.setClassName("com.clw.btmusic", "com.clw.btmusic.BTPlaybackService");
            return startService(i) != null;
        } catch (Throwable e) {
            return false;
        }
    }

    void sendMediaKey(int code) {
        long t = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0);
        KeyEvent up = new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0);
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        try {
            java.lang.reflect.Method m = AudioManager.class.getMethod("dispatchMediaKeyEvent", KeyEvent.class);
            m.invoke(am, down);
            m.invoke(am, up);
            return;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        Intent i1 = new Intent(Intent.ACTION_MEDIA_BUTTON);
        i1.putExtra(Intent.EXTRA_KEY_EVENT, down);
        sendOrderedBroadcast(i1, null);
        Intent i2 = new Intent(Intent.ACTION_MEDIA_BUTTON);
        i2.putExtra(Intent.EXTRA_KEY_EVENT, up);
        sendOrderedBroadcast(i2, null);
    }

    private void updatePlayIcon() {
        if (playIc == null) return;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        boolean on = playingState != null ? playingState : am.isMusicActive();
        playIc.setImageBitmap(asset(on ? "ic/pause.png" : "ic/play_arrow.png"));
        if (ckDot != null) ckDot.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
    }

    // ───────────────────────── pista en reproducción ─────────────────────────

    private void showTrack(NowPlaying.Track t) {
        long now = SystemClock.elapsedRealtime();
        if ("bt".equals(t.origin) && t.positionMs >= 0) { btPosMs = t.positionMs; btPosAt = now; }
        // Pantalla HCN con una canción local sonando (issue #5): el celular conectado por Bluetooth manda su canción
        // aunque esté en pausa; no reemplaza la del equipo. Al cambiar de fuente, el equipo borra el archivo y entra.
        if ("bt".equals(t.origin) && "hcn".equals(curOrigin) && Hcn.blocksBt()) return;
        boolean hasContent = t.title != null || t.artist != null;
        // Un aviso sin pista de otra fuente (p. ej. el sistema cuando entra la cámara de reversa)
        // no debe borrar ni pausar lo que muestra la fuente actual.
        if (curOrigin != null && !curOrigin.equals(t.origin) && !hasContent) return;
        // Con Android Auto conectado el celular manda la misma canción también por Bluetooth (AVRCP), a cada segundo
        // y a veces sin título (solo tiempo o estado). Mientras Android Auto sea la fuente, Bluetooth solo aporta
        // tiempo y estado: nunca cambia la etiqueta ni borra la pista. Antes esos avisos sin título ponían
        // «Bluetooth» y la notificación de Open Headunit volvía a poner «Android Auto»: la etiqueta titilaba.
        // Al quitar el cable, la canción de Bluetooth (cada 2 s) puede llegar antes que checkAaGone: antes cambiaba la
        // etiqueta a «Bluetooth» y la carátula de Android Auto se quedaba (Andrés, 16 nov.). Primero se hace la
        // desconexión completa (carátula fuera, registro, app Bluetooth) y después sigue lo de Bluetooth.
        if ("bt".equals(t.origin) && "Android Auto".equals(curSource) && !"rcc".equals(curOrigin) && !aaRunning())
            checkAaGone(false);
        boolean aaOwns = "rcc".equals(curOrigin) || ("Android Auto".equals(curSource) && aaRunning());
        // La canción vino de la notificación de Open Headunit (celular solo por cable, sin Bluetooth): lo que mande
        // Bluetooth con otro título es de otro celular o lo que la app Bluetooth recordaba. No lo reemplaza.
        // Excepción: Android Auto en pausa y el Bluetooth sí está sonando otra cosa.
        if ("aa".equals(curOrigin) && "bt".equals(t.origin) && aaRunning()
                && (t.clear || (t.title != null && !sameTitle(t.title, NotifArt.lastTitle)
                    && !textsMatch(NotifArt.lastTexts, t.title)))) {
            boolean aaPaused = Boolean.FALSE.equals(NotifArt.lastPlaying) || now - NotifArt.lastAt > 60000;
            if (t.clear || !aaPaused || !Boolean.TRUE.equals(t.playing)) return;
        }
        if (aaOwns && "bt".equals(t.origin)) {
            if (t.clear) return;
            if (t.polled && Boolean.FALSE.equals(t.playing)) t.playing = null; // estado local del servicio, no el real
            if (t.title == null || sameTitle(t.title, curTitle)) {
                t.title = null;
                t.source = null;
                t.artist = null;
                hasContent = false;
            } else if ("Android Auto".equals(curSource)) {
                // Canción nueva: la notificación de Open Headunit suele llegar un instante después.
                // Se mantiene «Android Auto» unos segundos; si no llega, pasa a Bluetooth.
                t.source = null;
                aaWaitTitle = t.title;
                h.removeCallbacks(aaWait);
                h.postDelayed(aaWait, 5000);
            }
        }
        if (hasContent && !t.clear) curOrigin = t.origin;
        if (t.clear) {
            curOrigin = null;
            curTitle = curArtist = curSource = null;
            curArt = null;
            durMs = -1;
            posKnown = false;
            playingState = false;
            exportarBt.renderTrack();
            return;
        }
        boolean newTrack = t.title != null && !t.title.equals(curTitle);
        if (newTrack) {
            posBaseMs = 0;
            posBaseAt = now;
            posKnown = true;
            posSrc = "canción nueva";
            durMs = -1;
            if (!t.artSet) curArt = null;
            // ¿La notificación de Open Headunit ya trae la carátula de esta canción?
            if (!t.artSet && NotifArt.lastArt != null && textsMatch(NotifArt.lastTexts, t.title) && aaRunning()) {
                curArt = NotifArt.lastArt;
                t.source = "Android Auto";
                aaWaitTitle = null;
                h.removeCallbacks(aaWait);
            }
        }
        if (t.title != null) curTitle = t.title;
        if (t.artist != null) curArtist = t.artist;
        if (t.source != null) curSource = t.source;
        if (t.durationMs > 0) durMs = t.durationMs;
        if (t.artSet) curArt = t.art;
        long pos = exportarBt.currentPos();
        if (t.positionMs >= 0) {
            // Con Android Auto, el tiempo bueno es el de la notificación de Open Headunit: si otra fuente (Bluetooth)
            // manda uno que se aleja más de 3 s, es el que no se corrigió al adelantar en el celular y se ignora.
            long aa = "aa".equals(t.origin) ? -1 : aaPosNow();
            if (aa >= 0 && Math.abs(t.positionMs - aa) > 3000) { pos = aa; posKnown = true; posSrc = "Android Auto"; }
            else { pos = t.positionMs; posKnown = true; posSrc = String.valueOf(t.origin); }
        }
        if (t.playing != null) {
            playingState = t.playing;
        }
        posBaseMs = pos;
        posBaseAt = now;
        exportarBt.renderTrack();
    }

    /** Misma canción aunque una fuente la mande recortada o con otras mayúsculas. */
    private static boolean sameTitle(String a, String b) {
        if (a == null || b == null) return false;
        String x = a.trim().toLowerCase(ES), y = b.trim().toLowerCase(ES);
        if (x.equals(y)) return true;
        return Math.min(x.length(), y.length()) > 8 && (x.startsWith(y) || y.startsWith(x));
    }

    /**
     * Android Auto sigue conectado: Open Headunit corriendo y, además, el celular conectado por USB en modo
     * Android Auto (o, si nunca se vio por USB, p. ej. inalámbrico, una notificación de Open Headunit reciente).
     * Open Headunit sigue corriendo después de quitar el cable, así que el proceso solo no basta.
     * Se revisa cada 3 s como máximo.
     */
    private static boolean aaSim;   // gancho «aa-simular:1» (pruebas)

    boolean aaRunning() {
        if (aaSim) return true;
        long now = SystemClock.elapsedRealtime();
        if (now - aaCheckedAt > 3000) {
            aaCheckedAt = now;
            boolean alive = processRunning(PKG_HUR);
            if (alive) {
                int usb = aaUsbState();
                if (usb == 1) aaUsbSeen = true;
                else if (usb == 0) alive = !aaUsbSeen && NotifArt.lastAt > 0 && now - NotifArt.lastAt < 15000;
            }
            aaRunningCached = alive;
        }
        return aaRunningCached;
    }

    /** 1 = hay un celular por USB en modo Android Auto (accesorio de Google), 0 = no hay, -1 = no se puede saber. */
    private int aaUsbState() {
        try {
            android.hardware.usb.UsbManager um = (android.hardware.usb.UsbManager) getSystemService(USB_SERVICE);
            if (um == null) return -1;
            java.util.HashMap<String, android.hardware.usb.UsbDevice> list = um.getDeviceList();
            if (list == null) return -1;
            for (android.hardware.usb.UsbDevice d : list.values())
                if (d.getVendorId() == 0x18D1 && d.getProductId() >= 0x2D00 && d.getProductId() <= 0x2D05) return 1;
            return 0;
        } catch (Throwable e) {
            return -1;
        }
    }
    private boolean aaUsbSeen;

    /**
     * Si Android Auto tenía la canción y se desconectó (se quitó el cable), la fuente pasa a Bluetooth y, si está
     * activado, abre un instante la app de música Bluetooth para que el sonido vuelva al Bluetooth.
     */
    private void checkAaGone(boolean now) {
        if (!"Android Auto".equals(curSource) || "rcc".equals(curOrigin)) return;
        if (now) aaCheckedAt = 0;
        if (aaRunning()) return;
        BtBridge.log("Android Auto se desconectó");
        aaWaitTitle = null;
        h.removeCallbacks(aaWait);
        if ("aa".equals(curOrigin)) {
            // La canción solo venía por Android Auto: se borra y entra lo que tenga Bluetooth (si hay).
            curOrigin = null;
            curTitle = curArtist = curSource = null;
            durMs = -1;
            posKnown = false;
            playingState = false;
        } else curSource = "Bluetooth";
        curArt = null;
        exportarBt.renderTrack();
        if (bt != null && bt.isConnected()) bt.refresh();
        if (prefs.getBoolean("aa_off_bt", true) && (clwBt || btMusicApp() != null)) {
            btRouted = false;
            openBtAudioApp(false);
        }
    }

    private final BroadcastReceiver usbOffReceiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            h.postDelayed(new Runnable() { public void run() { checkAaGone(true); } }, 1500);
        }
    };
    private long aaCheckedAt;
    private boolean aaRunningCached;
    private String aaWaitTitle;

    /** Si la canción nueva no llegó por la notificación de Android Auto, la fuente pasa a Bluetooth. */
    private final Runnable aaWait = new Runnable() {
        public void run() {
            String w = aaWaitTitle;
            aaWaitTitle = null;
            if (w == null || !"Android Auto".equals(curSource) || !sameTitle(w, curTitle)) return;
            curSource = "Bluetooth";
            curArt = null;
            exportarBt.renderTrack();
        }
    };

    private static boolean textsMatch(java.util.List<String> texts, String title) {
        if (texts == null || title == null) return false;
        String tt = title.trim().toLowerCase(ES);
        for (String s : texts) {
            if (s == null) continue;
            String x = s.trim().toLowerCase(ES);
            if (x.equals(tt) || (tt.length() > 3 && x.contains(tt))) return true;
        }
        return false;
    }

    /**
     * Notificación de Open Headunit. Si es la canción que ya se muestra, pone la carátula (y «Android Auto»).
     * Si es otra canción y Android Auto está conectado, la notificación pasa a ser la fuente: es el caso del
     * celular conectado solo por cable, sin Bluetooth, donde el título nunca llega por Bluetooth.
     */
    private void applyAaNotif(Bitmap art, java.util.List<String> texts) {
        long now = SystemClock.elapsedRealtime();
        String nt = NotifArt.lastTitle;
        boolean fresh = nt != null && NotifArt.lastAt > 0 && now - NotifArt.lastAt < 15000;
        boolean match = curTitle != null && (sameTitle(nt, curTitle) || textsMatch(texts, curTitle));
        if (!match) {
            if (!fresh || "rcc".equals(curOrigin) || "ms".equals(curOrigin) || !aaRunning()) return;
            BtBridge.log("Android Auto: " + nt);
            curOrigin = "aa";
            curTitle = nt;
            curArtist = NotifArt.lastArtist;
            curSource = "Android Auto";
            curArt = art;
            durMs = NotifArt.lastDurMs > 0 ? NotifArt.lastDurMs : -1;
            posBaseMs = Math.max(0, NotifArt.lastPosMs);
            posBaseAt = now;
            posKnown = NotifArt.lastPosMs >= 0;
            if (posKnown) posSrc = "Android Auto";
            if (NotifArt.lastPlaying != null) playingState = NotifArt.lastPlaying;
            aaWaitTitle = null;
            h.removeCallbacks(aaWait);
            exportarBt.renderTrack();
            return;
        }
        boolean own = "aa".equals(curOrigin);
        // Al quitar el cable Open Headunit manda una última notificación: sin Android Auto no se pone su carátula.
        if (!aaRunning()) return;
        if (art == null && !own) {
            // sin carátula no cambia la etiqueta ni la carátula, pero el tiempo sí se corrige
            if (fresh && aaFixPos(now)) exportarBt.renderTrack();
            return;
        }
        if (aaWaitTitle != null && sameTitle(aaWaitTitle, curTitle)) { aaWaitTitle = null; h.removeCallbacks(aaWait); }
        if (art != null) curArt = art;
        curSource = "Android Auto";
        if (own && fresh) {
            // Sin Bluetooth, el tiempo y el estado también salen de la notificación.
            if (curArtist == null && NotifArt.lastArtist != null) curArtist = NotifArt.lastArtist;
            if (NotifArt.lastDurMs > 0) durMs = NotifArt.lastDurMs;
            if (NotifArt.lastPosMs >= 0) { posBaseMs = NotifArt.lastPosMs; posBaseAt = now; posKnown = true; posSrc = "Android Auto"; }
            if (NotifArt.lastPlaying != null) playingState = NotifArt.lastPlaying;
        } else if (fresh) {
            aaFixPos(now);
        }
        exportarBt.renderTrack();
    }

    /**
     * La canción llega por otra fuente (el control remoto de Open Headunit, «rcc», o Bluetooth), que no trae el
     * tiempo o no lo corrige al adelantar desde el celular (Andrés, 18 nov.: adelantó de 0:46 a 2:34 y iGARAGE
     * siguió en 1:11). La notificación de Open Headunit sí lo trae cada segundo: si se aleja más de 3 s de lo que
     * cuenta iGARAGE, manda la notificación. Con 3 s de margen no se mueve por el redondeo. Devuelve si corrigió.
     */
    private boolean aaFixPos(long now) {
        if (NotifArt.lastPosMs < 0) return false;
        if (durMs <= 0 && NotifArt.lastDurMs > 0) durMs = NotifArt.lastDurMs;
        if (posKnown && Math.abs(exportarBt.currentPos() - NotifArt.lastPosMs) <= 3000) return false;
        posBaseMs = NotifArt.lastPosMs;
        posBaseAt = now;
        posKnown = true;
        posSrc = "Android Auto (corregido)";
        return true;
    }

    /** Tiempo de la notificación de Open Headunit si es de la canción actual y de hace 5 s o menos; si no, -1. */
    private long aaPosNow() {
        if (NotifArt.lastPosMs < 0 || NotifArt.lastAt == 0 || curTitle == null) return -1;
        long age = SystemClock.elapsedRealtime() - NotifArt.lastAt;
        if (age > 5000 || !aaRunning()) return -1;
        if (!sameTitle(NotifArt.lastTitle, curTitle) && !textsMatch(NotifArt.lastTexts, curTitle)) return -1;
        return NotifArt.lastPosMs + (Boolean.FALSE.equals(NotifArt.lastPlaying) ? 0 : age);
    }

    void showPlayerDiag() {
        String msg = "Fuente: " + (curOrigin != null ? curOrigin : "—") + " / " + (curSource != null ? curSource : "—")
                + "\nPista: " + curTitle + " — " + curArtist
                + "\nCarátula: " + (curArt != null ? curArt.getWidth() + "x" + curArt.getHeight() : "no")
                + "\nCarátula de internet: " + (prefs.getBoolean("cover_online", false) ? CoverFetch.lastInfo
                    + (coverArt != null ? " · en pantalla " + coverArt.getWidth() + "x" + coverArt.getHeight() : "") : "apagada")
                + "\nTiempo en iGARAGE: " + (exportarBt.currentPos() / 1000) + "/" + (durMs / 1000) + " s · " + posSrc
                + "\nÚltimo tiempo por Bluetooth: " + (btPosMs < 0 ? "ninguno"
                    : (btPosMs / 1000) + " s, hace " + ((SystemClock.elapsedRealtime() - btPosAt) / 1000) + " s")
                + "\n\nLector de notificaciones (accesibilidad): " + (NotifArt.running ? "ACTIVO" : "apagado")
                + "\nÚltima notificación de Open Headunit: " + (NotifArt.lastAt == 0 ? "ninguna"
                    : ((SystemClock.elapsedRealtime() - NotifArt.lastAt) / 1000) + " s, carátula "
                    + (NotifArt.lastArt != null ? "sí" : "no") + ", textos " + NotifArt.lastTexts
                    + "\n  leída: «" + NotifArt.lastTitle + "» — " + NotifArt.lastArtist
                    + " · " + (NotifArt.lastPosMs / 1000) + "/" + (NotifArt.lastDurMs / 1000) + " s · "
                    + (NotifArt.lastPlaying == null ? "estado ?" : NotifArt.lastPlaying ? "sonando" : "en pausa"))
                + "\nOpen Headunit corriendo: " + (processRunning(PKG_HUR) ? "sí" : "no")
                + " · celular por USB en modo Android Auto: " + (aaUsbState() == 1 ? "sí" : aaUsbState() == 0 ? "no" : "no se sabe")
                + "\nAndroid Auto conectado (para iGARAGE): " + (aaRunning() ? "sí" : "no")
                + "\nApps de Android Auto / CarPlay con notificación: " + Projection.describe(Projection.any)
                + " · multimedia: " + Projection.describe(Projection.media)
                + "\n▶ sin nada sonando abre tu app de música: " + (projectionActive() ? "no (Android Auto / CarPlay conectado)" : "sí")
                + "\n\nMúsica de cualquier app (Android 5+): " + (SDK < 21 ? "no aplica en este Android"
                    : "acceso a notificaciones " + (Modern.notificationAccess(this) ? "SÍ" : "NO") + " · lector conectado " + (MediaListener.connected ? "sí" : "no")
                    + "\nSonido de música en el sistema: " + (((AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive() ? "sí" : "no")
                    + "\nSesiones multimedia: " + MediaWatcher.report())
                + "\n\n" + Hcn.report()
                + "\n" + Tw.report()
                + "\nBluetooth del sistema (AVRCP): " + (NowPlaying.avrcpAt == 0 ? "ningún aviso"
                    : NowPlaying.avrcpCount + " avisos, el último hace " + ((SystemClock.elapsedRealtime() - NowPlaying.avrcpAt) / 1000)
                    + " s: " + NowPlaying.avrcpLast)
                + "\nApp Bluetooth conectada: " + (bt != null && bt.isConnected() ? "sí" : "no")
                + "\nAudio Bluetooth automático: " + (clwBt ? (btAutoOn() ? "activado" : "desactivado") : "no aplica (otra marca)")
                + (clwBt ? "" : "\nApp de música Bluetooth: " + (btMusicApp() != null ? btMusicApp().getPackageName() : "no encontrada")
                    + " · abrir al conectar: " + (prefs.getBoolean("bt_open_connect", false) ? "sí" : "no"))
                + "\nSonido en Bluetooth (estimado): " + (btRouted ? "sí" : "no") + " · app al frente: " + topPackage()
                + "\nActivaciones: " + BtBridge.activations
                + "\n\nEventos Bluetooth:\n" + BtBridge.logText();
        new TB(this, dlg()).diag()
            .setTitle("Diagnóstico del reproductor")
            .setMessage(msg)
            .setPositiveButton("OK", null)
            .setNeutralButton("Accesibilidad", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { exportarBt.openAccessibility(); }
            })
            .setNegativeButton("Exportar app Bluetooth", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { exportarBt.btExport(); }
            })
            .show();
    }

    // ───────────────────────── exportar la app Bluetooth de fábrica (2.38, #79) ─────────────────────────

    static final int REQ_BTEXP_W = 85, REQ_BTEXP_CREATE = 86;
    List<BtExport.App> btExportPending;

    // (vive en ExportarBt.java)

    private final Runnable progressTick = new Runnable() {
        public void run() {
            exportarBt.updateProgress();
            h.postDelayed(this, 1000);
        }
    };

    // ───────────────────────── configuración ─────────────────────────

    void openSettings() { showSettings(C_VEHICLE); }

    void usbHelp() {
        new TB(this, dlg())
            .setTitle("«Ninguna aplic. funciona con este accesorio USB»")
            .setMessage("Ese aviso lo causa una app de espejo de fábrica (EasyConnection/CarbitLink) que toma el USB antes que la app que elegiste.\n\n1. Desconecta el celular.\n2. Ajustes → Aplicaciones → EasyConnection → «Borrar datos».\n3. Apaga y enciende el carro.\n4. En Open Headunit → USB, si tu celular aparece como «Ignorado», tócalo para permitirlo.")
            .setPositiveButton("Abrir EasyConnection", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    for (String p : USB_HOGS) if (installed(p)) {
                        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) { Guard.soft(ignored); }
                        return;
                    }
                    toast("No hay apps de espejo instaladas");
                }
            })
            .setNegativeButton("Cerrar", null).show();
    }

    void runDiag() {
        toast("Exportando… puede tardar un minuto");
        new Thread(new Runnable() {
            public void run() {
                final String r = Diag.export(Main.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        new TB(Main.this, dlg())
                            .setTitle("Diagnóstico listo")
                            .setMessage("Se guardó en:\n" + r + "\n\nCopia la carpeta GarageDiag a una memoria USB y adjúntala en un «issue» del repositorio de iGARAGE en GitHub.")
                            .setPositiveButton("OK", null).show();
                    }
                });
            }
        }).start();
    }

    private String clockLabel() {
        String c = prefs.getString("clock", "auto");
        return "12".equals(c) ? "12 horas" : "24".equals(c) ? "24 horas" : "Automático";
    }

    private void chooseClock() {
        final String[] opts = {"Automático", "12 horas (a.m./p.m.)", "24 horas"};
        final String[] vals = {"auto", "12", "24"};
        new TB(this, dlg())
            .setTitle("Formato de hora")
            .setItems(opts, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    prefs.edit().putString("clock", vals[w]).apply();
                    updateClock();
                }
            }).show();
    }

    interface TextCb { void on(String v); }

    /** Texto libre en una ventana (nombre de un mantenimiento, etc.). */
    void askText(String title, String def, final TextCb cb) {
        final android.widget.EditText et = mant.field();
        et.setSingleLine(true);
        et.setText(def);
        et.setSelection(et.getText().length());
        FrameLayout wrap = new FrameLayout(this);
        int pad = (int) (20 * s);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et);
        new TB(this, dlg())
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { cb.on(et.getText().toString()); }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    void editText(final String key, String title, String def) {
        final android.widget.EditText et = mant.field();
        et.setSingleLine(true);
        et.setText(prefs.getString(key, def));
        et.setSelection(et.getText().length());
        FrameLayout wrap = new FrameLayout(this);
        int pad = (int) (20 * s);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et);
        new TB(this, dlg())
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    prefs.edit().putString(key, et.getText().toString().trim()).apply();
                    if ("city_manual".equals(key)) refreshWeatherNow();
                    if ("map_url".equals(key)) toast("Se aplicará al reiniciar iGARAGE");
                    if ("tomtom_key".equals(key) || "traffic_url".equals(key)) {
                        if ("tomtom_key".equals(key) && et.getText().toString().trim().length() > 0) {
                            prefs.edit().putBoolean("map_traffic", true).apply();
                            toast("Tráfico en vivo activado");
                        }
                        LiveMapView.clearTrafficCache();
                        if (liveMap != null) liveMap.invalidate();
                    }
                    if ("extra_actions".equals(key)) {
                        try { nowPlaying.stop(); nowPlaying.start(); } catch (Throwable ignored) { Guard.soft(ignored); }
                    }
                    builtW = 0;
                    build(root.getWidth(), root.getHeight());
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    // ───────────────────────── universal: asistente, color, foto, CarPlay ─────────────────────────

    static final String[] ACCENT_NAMES = {"iGARAGE", "Rojo", "Naranja", "Amarillo", "Verde", "Turquesa", "Azul", "Morado", "Rosa", "Plata"};
    static final int[] ACCENT_COLORS = {0xFFFE3211, 0xFFE3262F, 0xFFFF7A1A, 0xFFF5B800, 0xFF2DBE6C, 0xFF14B8B0, 0xFF2F7CF6, 0xFF8E5CF7, 0xFFE8457C, 0xFF9AA3AF};
    static final String[] CARPLAY_PKGS = {"com.zjinnova.zlink", "com.zjinnova.zlink5", "com.autokit", "cn.manstep.phonemirrorBox",
            "cn.manstep.phonemirrorBox.nomap", "com.suding.speedplay", "com.tlink.carplay", "com.syu.carlink", "com.carlinkit.autokit"};

    void rebuild() {
        builtW = 0;
        if (root.getWidth() > 0) build(root.getWidth(), root.getHeight());
    }

    void applyAccent() {
        RED = prefs.getInt("accent", Prem.ix3() ? Ix3.accent : Prem.mine() ? Custom.accent : Prem.pano() ? Panorama.ICE : 0xFF2F7CF6);
        int r = (RED >> 16) & 255, g = (RED >> 8) & 255, b = RED & 255;
        int br = (BG >> 16) & 255, bgc = (BG >> 8) & 255, bb = BG & 255, pct = LIGHT ? 16 : 18;
        RED_DARK = 0xFF000000 | ((r * pct / 100 + br * (100 - pct) / 100) << 16) | ((g * pct / 100 + bgc * (100 - pct) / 100) << 8) | (b * pct / 100 + bb * (100 - pct) / 100);
    }

    /** Usuario que actualiza desde una versión anterior: conserva su carro. Usuario nuevo: asistente. */
    private void migrateOrSetup() {
        if (prefs.getBoolean("setup_done", false)) return;
        boolean upgrade = false;
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            upgrade = pi.lastUpdateTime - pi.firstInstallTime > 60000;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        if (upgrade) {
            prefs.edit().putBoolean("setup_done", true).apply();
        } else {
            h.postDelayed(new Runnable() { public void run() { wizard(); } }, 600);
        }
    }

    /** Cambia el idioma («auto», «es», «en», «pt», «it», «de», «ms», «ar») y reconstruye la pantalla. */
    void setLanguage(String code) {
        prefs.edit().putString("lang", code).apply();
        I18n.set(this, "auto".equals(code) ? I18n.system() : code);
        rebuild();
    }

    /** Primer paso del asistente: idioma (preseleccionado el del sistema). */
    void wizard() {
        int sel = Math.max(0, java.util.Arrays.asList(I18n.CODES).indexOf(I18n.lang));
        wizardDlg = new TB(this, dlg()).raw()
            .setTitle("Idioma · Language · Langue · Lingua · Sprache · Bahasa · Dil · Nyelv · اللغة")
            .setSingleChoiceItems(I18n.NAMES, sel, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    d.dismiss();
                    setLanguage(I18n.CODES[w]);
                    wizardWelcome();
                }
            })
            .setCancelable(false)
            .show();
    }
    private android.app.Dialog wizardDlg;

    private void wizardWelcome() {
        new TB(this, dlg())
            .setTitle("Bienvenido a iGARAGE")
            .setMessage("Vamos a dejar el launcher a tu gusto: tu nombre, tu vehículo, el color y la foto. Toma menos de un minuto y lo puedes cambiar después en el engranaje ⚙.")
            .setPositiveButton("Empezar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    ask("user_name", "¿Cómo te llamas?", "", new Runnable() { public void run() {
                    ask("car_name", "Nombre del vehículo (ej.: Mazda 2, Spark GT)", "Mi vehículo", new Runnable() { public void run() {
                    ask("car_tag", "Etiqueta corta (versión o placa). Déjalo vacío si no quieres", "", new Runnable() { public void run() {
                    chooseAccent(new Runnable() { public void run() {
                    chooseFontSize(new Runnable() { public void run() {
                        prefs.edit().putBoolean("setup_done", true).apply();
                        rebuild();
                        reviewShortcuts(new Runnable() { public void run() {
                            if (!inicioPred.askDefaultHome(new Runnable() { public void run() { pickPhoto(); } })) pickPhoto();
                        } });
                    }});
                    }});
                    }});
                    }});
                    }});
                }
            })
            .setNegativeButton("Después", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { prefs.edit().putBoolean("setup_done", true).apply(); }
            })
            .show();
    }

    // ── asistente: revisar qué app abre cada botón ──

    static final String[][] REVIEW = {{"radio", "Radio"}, {"bt", "Bluetooth"}, {"btaudio", "Música Bluetooth"}, {"cam", "Cámara"}, {"files", "Archivos"}, {"aa", "Android Auto"}};

    /** Qué app abre cada botón en esta pantalla: la elegida o la que iGARAGE detectó. */
    String shortcutLabel(String key) {
        String c = prefs.getString(key, null);
        if (c != null) return labelOf(c);
        if ("btaudio".equals(key)) { ComponentName cn = btMusicApp(); return cn != null ? "Automático · " + labelOf(cn.flattenToString()) : "No encontrada"; }
        if ("aa".equals(key)) {
            String p = prefs.getString("conn_app", null);
            if (p != null) return labelOf(p);
            List<String> cand = inicioPred.connCandidates();
            return cand.isEmpty() ? "No encontrada" : "Automático · " + labelOf(cand.get(0));
        }
        for (String[] sl : SLOTS) if (sl[0].equals(key)) {
            ResolveInfo r = find(sl[2], sl[3]);
            return r != null ? "Automático · " + r.loadLabel(getPackageManager()) : "No encontrada";
        }
        return "Automático";
    }

    /** Lista de botones con su app; tocar uno deja elegir otra. Funciona igual en cualquier versión de Android. */
    void reviewShortcuts(final Runnable next) {
        final String[] items = new String[REVIEW.length];
        for (int i = 0; i < REVIEW.length; i++) items[i] = REVIEW[i][1] + "\n    → " + shortcutLabel(REVIEW[i][0]);
        new TB(this, dlg())
            .setTitle("¿Qué app abre cada botón?")
            .setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, final int w) {
                    inicioPred.pickFor(REVIEW[w][0], REVIEW[w][1], new Runnable() { public void run() { reviewShortcuts(next); } });
                }
            })
            .setCancelable(false)
            .setPositiveButton("Están bien", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { refreshStates(); if (next != null) next.run(); }
            })
            .show();
    }

    private void ask(final String key, String title, String def, final Runnable next) {
        final android.widget.EditText et = mant.field();
        et.setSingleLine(true);
        et.setText(prefs.getString(key, def));
        et.setSelection(et.getText().length());
        FrameLayout wrap = new FrameLayout(this);
        int pad = (int) (20 * s);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et);
        new TB(this, dlg())
            .setTitle(title)
            .setView(wrap)
            .setCancelable(false)
            .setPositiveButton("Siguiente", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    prefs.edit().putString(key, et.getText().toString().trim()).apply();
                    if (next != null) next.run();
                }
            })
            .show();
    }

    /** Asistente (2.19): tamaño de la letra. */
    private void chooseFontSize(final Runnable next) {
        String[] o = {I18n.t("Pequeña"), I18n.t("Normal"), I18n.t("Grande"), I18n.t("Muy grande")};
        new TB(this, dlg()).raw()
            .setTitle(I18n.t("Tamaño de la letra"))
            .setSingleChoiceItems(o, prefs.getInt("font_size", 1), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                d.dismiss();
                prefs.edit().putInt("font_size", w).apply();
                rebuild();
                next.run();
            }})
            .setCancelable(false)
            .show();
    }

    private void chooseAccent(final Runnable next) {
        new TB(this, dlg())
            .setTitle("Color de acento")
            .setAdapter(new BaseAdapter() {
                public int getCount() { return ACCENT_NAMES.length; }
                public Object getItem(int p) { return ACCENT_NAMES[p]; }
                public long getItemId(int p) { return p; }
                public View getView(int p, View cv, ViewGroup parent) {
                    LinearLayout row = new LinearLayout(Main.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    int pad = (int) (14 * s);
                    row.setPadding(pad * 2, pad, pad, pad);
                    View dot = new View(Main.this);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(ACCENT_COLORS[p]);
                    dot.setBackground(g);
                    row.addView(dot, new LinearLayout.LayoutParams((int) (28 * s), (int) (28 * s)));
                    TextView t = tv(ACCENT_NAMES[p], 17, TEXT, false);
                    t.setPadding(pad, 0, 0, 0);
                    row.addView(t);
                    return row;
                }
            }, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    prefs.edit().putInt("accent", ACCENT_COLORS[w]).apply();
                    applyAccent();
                    if (next != null) next.run(); else rebuild();
                }
            })
            .setCancelable(next == null)
            .show();
    }

    // ── foto del vehículo ──

    private static final int REQ_PHOTO = 41;
    static final int REQ_LOGO = 96;
    static final String BOOT_LOGO = "boot_logo.png";

    /** Logo de la marca para la bienvenida: se elige una imagen; si tiene fondo liso, se le quita. */
    void pickBootLogo() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, I18n.t("Elige el logo de la marca")), REQ_LOGO);
        } catch (Throwable e) { toast(I18n.t("No hay una app para elegir imágenes")); }
    }

    void bootLogoPicked(final Uri uri) {
        new Thread(new Runnable() { public void run() {
            String err = null;
            try {
                Bitmap b = CarPhoto.decode(new CarPhoto.Opener() { public java.io.InputStream open() throws Exception { return getContentResolver().openInputStream(uri); } });
                b = CarPhoto.scaled(b, 600);
                Bitmap clean = null;
                try { clean = CarPhoto.removeBackground(b, 1); } catch (Throwable ignored) { Guard.soft(ignored); }
                if (clean != null) b = clean;
                java.io.FileOutputStream o = openFileOutput(BOOT_LOGO, MODE_PRIVATE);
                b.compress(Bitmap.CompressFormat.PNG, 100, o);
                o.close();
            } catch (Throwable e) { err = String.valueOf(e.getMessage()); }
            final String e2 = err;
            h.post(new Runnable() { public void run() {
                if (e2 != null) { toast(I18n.t("No se pudo usar esa imagen")); return; }
                prefs.edit().putString("boot_logo", "custom").apply();
                if (settingsView != null) showSettings(settingsCat);
                bienvenida.showWelcome(-1);
            }});
        }}).start();
    }

    void photoMenu() {
        final boolean has = CarPhoto.load(this) != null;
        String[] opts = has ? new String[]{"Elegir otra foto", "Quitar la foto"} : new String[]{"Elegir foto"};
        new TB(this, dlg())
            .setTitle("Foto del vehículo")
            .setItems(opts, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (w == 0) pickPhoto();
                    else { CarPhoto.delete(Main.this); rebuild(); }
                }
            }).show();
    }

    void pickPhoto() {
        new TB(this, dlg())
            .setTitle("¿De dónde sacamos la foto?")
            .setMessage("Consejo: usa una foto del carro de lado o de frente. Se usa tal cual, así que se ve mejor recortada (PNG sin fondo) o con un fondo liso.")
            .setPositiveButton("Memoria / USB", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { browseImages(); }
            })
            .setNeutralButton("Galería", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.setType("image/*");
                        startActivityForResult(Intent.createChooser(i, "Elige la foto"), REQ_PHOTO);
                    } catch (Throwable e) { browseImages(); }
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_HOME) { inicioPred.homeResult(); return; }
        if (req == REQ_LOGO) { if (res == RESULT_OK && data != null && data.getData() != null) bootLogoPicked(data.getData()); return; }
        if (req == ThemeStudio.REQ_OPEN) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                String err = ThemeStudio.picked(this, prefs, data.getData());
                if (err == null) carbonoUi.customThemeSaved(); else toast(I18n.t("No se pudo importar el tema:") + " " + I18n.t(err));
            }
            return;
        }
        if (Canal.PLAY && (req == REQ_MAP_DOC || req == REQ_VIDEO_TREE)) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                if (req == REQ_MAP_DOC) personalizar.mapDocumentPicked(data.getData()); else personalizar.videoTreePicked(data.getData());
            } else videoTreeFromPicker = false;
            return;
        }
        if (req == REQ_BTEXP_CREATE) {
            if (res == RESULT_OK && data != null && data.getData() != null) exportarBt.btExportDocument(data.getData());
            else btExportPending = null;
            return;
        }
        if (req == REQ_BACKUP_CREATE || req == REQ_BACKUP_OPEN) {
            if (res == RESULT_OK && data != null && data.getData() != null) copias.backupDocument(data.getData(), req == REQ_BACKUP_CREATE);
            return;
        }
        if (req == REQ_ICON) {
            ImageCb cb = iconWait;
            iconWait = null;
            if (cb != null && res == RESULT_OK && data != null && data.getData() != null) {
                final Uri uri = data.getData();
                cb.on(new CarPhoto.Opener() {
                    public InputStream open() throws Exception { return getContentResolver().openInputStream(uri); }
                });
            }
            return;
        }
        if (req != REQ_PHOTO || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        processPhoto(new CarPhoto.Opener() {
            public InputStream open() throws Exception { return getContentResolver().openInputStream(uri); }
        });
    }

    private void browseImages() {
        // versión Play en Android 11+: Android no deja buscar fotos en la memoria; se eligen con su selector
        if (Canal.PLAY && Store.saf()) { pickImageDocument(REQ_PHOTO, null); return; }
        findImages(15000, "Buscando fotos…", new FilesCb() {
            public void on(final List<File> found) {
                if (found.isEmpty()) {
                    toast("No encontré fotos (.jpg/.png). Cópialas a la memoria USB o a Download.");
                    return;
                }
                final int n = Math.min(found.size(), 80);
                String[] names = new String[n];
                for (int i = 0; i < n; i++) names[i] = found.get(i).getName() + "  ·  " + found.get(i).getParentFile().getName();
                new TB(Main.this, dlg())
                    .setTitle("Elige la foto")
                    .setItems(names, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            final File f = found.get(w);
                            processPhoto(new CarPhoto.Opener() {
                                public InputStream open() throws Exception { return new java.io.FileInputStream(f); }
                            });
                        }
                    }).setNegativeButton("Cancelar", null).show();
            }
        });
    }

    interface FilesCb { void on(List<File> found); }

    /**
     * Versión Play en Android 11+: «Memoria / USB» abre el selector de archivos de Android con imágenes (llega a las
     * USB y no pide permisos). La foto vuelve por onActivityResult (REQ_PHOTO, o REQ_ICON con su ImageCb).
     */
    void pickImageDocument(int req, ImageCb cb) {
        if (req == REQ_ICON) iconWait = cb;
        try { startActivityForResult(Store.openDocument("image/*"), req); }
        catch (Throwable e) { iconWait = null; toast("No se pudo abrir el selector de archivos"); }
    }

    /** Imágenes de la memoria y de las USB, las más nuevas primero (se buscan en segundo plano). */
    void findImages(final long minBytes, String msg, final FilesCb cb) {
        final ProgressDialogLite pd = new ProgressDialogLite(msg);
        new Thread(new Runnable() {
            public void run() {
                final List<File> found = new ArrayList<File>();
                File ext = android.os.Environment.getExternalStorageDirectory();
                String[] roots = {ext.getAbsolutePath(), "/mnt", "/storage", "/udisk", "/mnt/usb_storage"};
                synchronized (scanned) {
                    scanned.clear();   // si no, la segunda búsqueda se saltaba las carpetas ya vistas
                    scannedFiles.clear();
                    for (String r : roots) scanImages(new File(r), 4, found, minBytes);
                }
                Collections.sort(found, new Comparator<File>() {
                    public int compare(File a, File b) { long x = b.lastModified() - a.lastModified(); return x > 0 ? 1 : x < 0 ? -1 : 0; }
                });
                runOnUiThread(new Runnable() {
                    public void run() {
                        pd.dismiss();
                        cb.on(found);
                    }
                });
            }
        }).start();
    }

    private final java.util.HashSet<String> scanned = new java.util.HashSet<String>();
    /** Imágenes ya listadas: una carpeta raíz que también cuelga de otra (/mnt/usb_storage en /mnt) salía dos veces. */
    private final java.util.HashSet<String> scannedFiles = new java.util.HashSet<String>();

    private void scanImages(File dir, int depth, List<File> out, long minBytes) {
        if (depth < 0 || dir == null || out.size() > 400) return;
        String canon = dir.getAbsolutePath();
        try {
            canon = dir.getCanonicalPath();
            if (!scanned.add(canon) && depth < 4) return;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName().toLowerCase(ES);
            if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"))
                    && f.length() > minBytes && !n.startsWith(".") && scannedFiles.add(canon + "/" + f.getName())) out.add(f);
        }
        for (File f : fs) {
            String n = f.getName();
            if (f.isDirectory() && !n.startsWith(".") && !"Android".equals(n) && !"LOST.DIR".equals(n)
                    && !n.equalsIgnoreCase("thumbnails") && !"GarageDiag".equals(n)) scanImages(f, depth - 1, out, minBytes);
        }
    }

    private void processPhoto(final CarPhoto.Opener opener) {
        // 2.18 (Andrés): ya no se quita el fondo solo; la foto se usa tal cual (derecha) y quitarlo es opcional
        final ProgressDialogLite pd = new ProgressDialogLite("Abriendo la foto…");
        new Thread(new Runnable() {
            public void run() {
                Bitmap src = null;
                String err = null;
                boolean already = false;
                try {
                    src = CarPhoto.decode(opener);
                    already = CarPhoto.hasTransparency(src);
                } catch (Throwable e) {
                    err = e.getMessage();
                }
                final Bitmap fsrc = src;
                final String ferr = err;
                final boolean falready = already;
                runOnUiThread(new Runnable() {
                    public void run() {
                        pd.dismiss();
                        if (fsrc == null) { toast("No se pudo abrir la imagen" + (ferr != null ? ": " + ferr : "")); return; }
                        previewPhoto(fsrc, null, 0, falready);
                    }
                });
            }
        }).start();
    }

    /**
     * Vista previa de la foto. Sin recortar: se guarda tal cual (achicada). «Quitar el fondo» es opcional y se puede
     * repetir con más fuerza; «Usar la foto original» vuelve a la foto completa.
     */
    private void previewPhoto(final Bitmap src, final Bitmap cut, final int strength, final boolean already) {
        final Bitmap shown = cut != null ? CarPhoto.fitToCard(cut) : already ? CarPhoto.fitToCard(src) : CarPhoto.scaled(src, 900);
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(CARD);
        int pad = (int) (16 * s);
        box.setPadding(pad, pad, pad, pad);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(shown);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams ivlp = new FrameLayout.LayoutParams((int) (396 * s), (int) (240 * s));
        ivlp.gravity = Gravity.CENTER;   // en pantallas anchas la foto quedaba pegada a la izquierda
        box.addView(iv, ivlp);
        String title = already ? "La foto ya trae fondo transparente"
                : cut == null ? "Vista previa"
                : "Sin fondo · nivel " + (strength + 1) + " de 4" + (strength >= 2 ? " (también quita el reflejo del piso)" : "");
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(box);
        final AlertDialog[] dref = new AlertDialog[1];
        if (cut != null) {
            // botón de verdad (no un letrero): volver a la foto completa
            TextView back = tv("Usar la foto original, con fondo", 14, TEXT, true);
            back.setGravity(Gravity.CENTER);
            back.setBackground(round(BTN, 12));
            back.setPadding(pad, (int) (12 * s), pad, (int) (12 * s));
            back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                previewPhoto(src, null, 0, false);
            }});
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(pad, pad / 2, pad, 0);
            col.addView(back, lp);
        }
        AlertDialog.Builder b = new TB(this, dlg())
            .setTitle(title)
            .setView(col)
            .setPositiveButton("Usar esta", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (CarPhoto.save(Main.this, shown)) { toast("Foto guardada"); rebuild(); }
                    else toast("No se pudo guardar la foto");
                }
            })
            .setNegativeButton("Cancelar", null);
        if (!already && strength < 3) {
            b.setNeutralButton(cut == null ? "Quitar el fondo" : "Quitar más fondo", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    final int next = cut == null ? 1 : strength + 1;
                    final ProgressDialogLite pd = new ProgressDialogLite("Quitando el fondo…");
                    new Thread(new Runnable() {
                        public void run() {
                            Bitmap c2 = null;
                            try { c2 = CarPhoto.removeBackground(src, next); } catch (Throwable ignored) { Guard.soft(ignored); }
                            final Bitmap fc2 = c2;
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    pd.dismiss();
                                    if (fc2 == null && cut == null) { toast("No se detectó un fondo liso: se usa la foto tal cual"); previewPhoto(src, null, 0, false); }
                                    else previewPhoto(src, fc2 != null ? fc2 : cut, fc2 != null ? next : strength, false);
                                }
                            });
                        }
                    }).start();
                }
            });
        }
        dref[0] = b.show();
    }

    /** Diálogo de espera simple (compatible con Android 4.1). */
    class ProgressDialogLite {
        private final AlertDialog d;
        ProgressDialogLite(String msg) {
            LinearLayout l = new LinearLayout(Main.this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            int pad = (int) (22 * s);
            l.setPadding(pad, pad, pad, pad);
            l.addView(new android.widget.ProgressBar(Main.this));
            TextView t = tv(msg, 16, TEXT, false);
            t.setPadding(pad, 0, 0, 0);
            l.addView(t);
            d = new TB(Main.this, dlg()).setView(l).setCancelable(false).create();
            d.show();
        }
        void dismiss() { try { d.dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); } }
    }

    // ── CarPlay (requiere adaptador USB con su app) ──

    /** App de proyección integrada en la pantalla (ZLink, CarLink, TLink, AutoKit…): suele manejar Android Auto y CarPlay. */
    String nativeProjectionApp() {
        for (String p : CARPLAY_PKGS) if (installed(p)) return p;
        ResolveInfo r = find("carplay|zlink|carlink|autokit|tlink|speedplay", "carplay|zlink|carlink|autokit|tlink");
        // EasyConnection/Carbit es solo espejo de pantalla: no es Android Auto ni CarPlay
        if (r != null && r.activityInfo.packageName.startsWith("net.easyconn")) return null;
        return r != null ? r.activityInfo.packageName : null;
    }

    String carPlayApp() {
        String saved = prefs.getString("carplay", null);
        if (saved != null) return saved;
        return nativeProjectionApp();
    }

    /** Nombre visible de un paquete o de un componente guardado. */
    String labelOf(String pkgOrComponent) {
        try {
            String pkg = pkgOrComponent.contains("/") ? ComponentName.unflattenFromString(pkgOrComponent).getPackageName() : pkgOrComponent;
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Throwable e) {
            return "App elegida";
        }
    }

    void openCarPlay() {
        if (launchSaved("carplay")) return;
        String p = nativeProjectionApp();
        if (p != null && launchPkg(p)) return;
        new TB(this, dlg())
            .setTitle("Apple CarPlay")
            .setMessage("CarPlay necesita un chip de autenticación de Apple dentro del equipo, así que no se puede activar solo con una app.\n\n• Si tu pantalla trae CarPlay integrado, deja presionado este botón y elige su app (ZLink, CarLink, TLink…).\n• Si no, puedes usar un adaptador CarPlay USB para pantallas Android (tipo Carlinkit/AutoKit): instala su app y este botón la abrirá.")
            .setPositiveButton("Entendido", null)
            .setNeutralButton("Elegir app", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { inicioPred.pickFor("carplay", "CarPlay"); }
            }).show();
    }

    // ───────────────────────── tema (oscuro / claro / automático) ─────────────────────────

    static int dlg() { return LIGHT ? AlertDialog.THEME_DEVICE_DEFAULT_LIGHT : AlertDialog.THEME_DEVICE_DEFAULT_DARK; }

    private void applyTheme() {
        String mode = prefs.getString("theme", "dark");
        LIGHT = !themeDark(mode);
        MAP_LIGHT = mapLight();
        if (LIGHT) {
            BG = 0xFFE9ECF1; CARD = 0xFFFFFFFF; INNER = 0xFFF1F3F7; BTN = 0xFFE2E6EC; DOCK = 0xFFDDE1E8;
            TEXT = 0xFF14161B; MUTED = 0xFF6B7280; SOFT = 0xFF3A404C; CIRCLE = 0xFFFFFFFF; ICON = 0xFF2B303A;
        } else {
            BG = 0xFF15171C; CARD = 0xFF1E2128; INNER = 0xFF262A33; BTN = 0xFF2A2E37; DOCK = 0xFF0D0E11;
            TEXT = 0xFFF2F3F5; MUTED = 0xFF8B9099; SOFT = 0xFFC5C8CE; CIRCLE = 0xFF23262E; ICON = 0xFFFFFFFF;
        }
    }

    // ── Espera antes de cambiar de tema (Auto, Sistema y Luces) ──
    // Caso típico: de noche, al apagar el carro se apagan las luces y la pantalla pasaba a claro de golpe.
    // Cada sentido tiene su espera (por defecto 0 = como siempre). El tema que se ve se guarda en theme_last_dark,
    // así que al encender de nuevo la pantalla arranca con el último tema y la espera también se respeta.
    static final int[] THEME_DELAYS = {0, 1, 2, 3, 4, 5};
    static final String[] THEME_DELAY_LBL = {"Sin espera", "1 s", "2 s", "3 s", "4 s", "5 s"};
    private Boolean themeShown, themeWant;
    private long themeWantAt;
    private boolean themeForce;

    /**
     * #86 (RGalindo2004): modo del mapa aparte del de la interfaz. «same» (de fábrica) = igual que la interfaz;
     * «auto» = por horario (el mismo de Apariencia → Tema); «system» = el modo oscuro de la pantalla (o las luces en FYT).
     */
    private boolean mapLight() {
        String m = prefs.getString("map_theme", "same");
        if ("dark".equals(m)) return false;
        if ("light".equals(m)) return true;
        if ("auto".equals(m)) return !darkHours();
        if ("system".equals(m)) return !systemNight();
        return LIGHT;
    }

    /** Lo que se ve ahora (interfaz y mapa): si cambia algo, se vuelve a armar la pantalla. */
    private int themeKey() { return (LIGHT ? 1 : 0) | (MAP_LIGHT ? 2 : 0); }

    /** ¿La interfaz o el mapa usan este modo («system», «auto»…)? */
    private boolean themeUses(String mode) {
        return mode.equals(prefs.getString("theme", "dark")) || mode.equals(prefs.getString("map_theme", "same"));
    }

    /** Lo que pide el modo elegido, sin espera: true = oscuro. */
    private boolean themeWanted(String mode) {
        if ("dark".equals(mode)) return true;
        if ("light".equals(mode)) return false;
        if ("system".equals(mode)) return systemNight();
        return darkHours();   // auto
    }

    /** Espera activada (Apariencia → Tema → «Espera para cambiar de tema»); apagada por defecto. */
    boolean themeDelayOn() { return prefs.getBoolean("theme_delay_on", false); }

    /** ¿Oscuro? Aplica la espera elegida para cada sentido; los modos Oscuro y Claro cambian al instante. */
    private boolean themeDark(String mode) {
        boolean want = themeWanted(mode);
        boolean manual = "dark".equals(mode) || "light".equals(mode);
        int dDark = Math.min(5, prefs.getInt("theme_delay_dark", 0)), dLight = Math.min(5, prefs.getInt("theme_delay_light", 0));
        if (manual || themeForce || !themeDelayOn() || (dDark <= 0 && dLight <= 0)) { themeForce = false; return themeSettle(want); }
        if (themeShown == null) themeShown = prefs.getBoolean("theme_last_dark", want);   // al arrancar: el último tema
        if (want == themeShown) {
            themeWant = null;
            h.removeCallbacks(themeRecheck);
            return want;
        }
        long now = SystemClock.elapsedRealtime();
        if (themeWant == null || themeWant != want) { themeWant = want; themeWantAt = now; }
        long left = themeWantAt + (want ? dDark : dLight) * 1000L - now;
        if (left <= 0) return themeSettle(want);
        h.removeCallbacks(themeRecheck);
        h.postDelayed(themeRecheck, left + 100);
        return themeShown;
    }

    private boolean themeSettle(boolean dark) {
        themeShown = dark;
        themeWant = null;
        h.removeCallbacks(themeRecheck);
        if (prefs.getBoolean("theme_last_dark", !dark) != dark) prefs.edit().putBoolean("theme_last_dark", dark).apply();
        return dark;
    }

    /** Cambio pedido por el usuario (modo, horario…): se aplica ya, sin espera. */
    void applyThemeNow() {
        themeForce = true;
        applyTheme();
    }

    private final Runnable themeRecheck = new Runnable() { public void run() {
        try {
            if (root == null) return;
            int was = themeKey();
            applyTheme();
            if (was != themeKey()) { applyAccent(); rebuild(); }
        } catch (Throwable e) { Guard.log("Tema con espera: " + e); }
    }};

    // ── Modo «Sistema» en pantallas FYT: sigue las luces (Settings.System car_mode = 1 con las luces encendidas) ──
    // En estas pantallas el modo oscuro de Android está bloqueado (mNightModeLocked), así que uiMode nunca cambia.

    /** Luces del carro si la pantalla es FYT y las informa: 1 encendidas, 0 apagadas; -1 si no (se usa uiMode). */
    private int fytLights() { return fytOn() ? Fyt.lights(this) : -1; }

    /** Encendieron o apagaron las luces: en el modo «Sistema» de una FYT se revisa el tema (con la espera elegida). */
    private final android.database.ContentObserver lightsObs = new android.database.ContentObserver(new Handler(android.os.Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) {
            try {
                if (prefs == null || root == null || !themeUses("system") || !fytOn()) return;
                h.removeCallbacks(brightApply);
                h.postDelayed(brightApply, 300);
            } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    };

    // ── Equipo: marca de la pantalla (Ajustes → Tu vehículo → Equipo) ──

    /**
     * Pantalla FYT: elegida a mano o detectada (pref hw = auto | generic | fyt).
     * Por defecto «generic»: nada cambia hasta que el usuario elige FYT o Automático.
     */
    boolean fytOn() {
        String hw = prefs.getString("hw", "generic");
        return "fyt".equals(hw) || ("auto".equals(hw) && Fyt.detect(this));
    }

    Fyt fyt;
    TextView carDataTv;

    /** Datos del carro de la FYT (batería y temperatura exterior): solo con la opción activada. */
    void startFyt() {
        if (fyt != null || !fytOn() || !prefs.getBoolean("fyt_data", false)) return;
        try {
            fyt = new Fyt(this, new Fyt.Listener() { public void onCarData() { updateCarData(); } });
            fyt.start();
        } catch (Throwable e) { Guard.log("FYT: " + e); fyt = null; }
    }

    void stopFyt() {
        if (fyt != null) try { fyt.stop(); } catch (Throwable ignored) { Guard.soft(ignored); }
        fyt = null;
        updateCarData();
    }

    /** Datos del carro en la barra de arriba, a la izquierda de los íconos de Wi-Fi y Bluetooth. */
    void addCarData(LinearLayout bar) {
        carDataTv = tv("", 15, TEXT, true);
        carDataTv.setPadding(0, 0, (int) (12 * s), 0);
        bar.addView(carDataTv);
        updateCarData();
    }

    /** «13,9 V · 17 °C»: lo que esté activado y haya llegado, o "" sin datos. */
    String carDataText() { return carDataText(false); }

    /** all = true: todo lo que llegó, aunque no se muestre en el inicio (para Ajustes). */
    String carDataText(boolean all) {
        if (fyt == null) return "";
        StringBuilder b = new StringBuilder();
        if (fyt.hasVolt() && (all || prefs.getBoolean("fyt_volt", false)))
            b.append(String.format(java.util.Locale.getDefault(), "%.1f V", fyt.voltDeci / 10f));
        if (fyt.hasTemp() && (all || prefs.getBoolean("fyt_temp", false))) {
            if (b.length() > 0) b.append("  ·  ");
            float c = fyt.tempDeci / 10f;
            boolean f = "F".equals(prefs.getString("temp_unit", "C"));
            b.append(Math.round(f ? c * 9f / 5f + 32 : c)).append(f ? " °F" : " °C");
        }
        return b.toString();
    }

    void updateCarData() {
        if (carDataTv == null) return;
        String t = carDataText();
        carDataTv.setText(t);
        carDataTv.setVisibility(t.length() == 0 ? View.GONE : View.VISIBLE);
    }

    /** Guarda la ubicación para el amanecer/atardecer solo si cambió bastante (~25 km): no escribe a cada lectura. */
    private void sunSpot(double la, double lo) {
        if (!Double.isNaN(sunLat) && Math.abs(la - sunLat) < 0.25 && Math.abs(lo - sunLon) < 0.25) return;
        sunLat = la; sunLon = lo;
        prefs.edit().putFloat("sun_lat", (float) la).putFloat("sun_lon", (float) lo).apply();
    }

    /**
     * Minutos del día (hora local) de la salida [0] y la puesta [1] del sol, sin internet (fórmulas de NOAA,
     * error de 1–2 min). null si ese día no sale o no se pone (zonas polares).
     */
    static int[] sunTimes(double lat, double lon, Calendar c) {
        double g = 2 * Math.PI / 365.0 * (c.get(Calendar.DAY_OF_YEAR) - 1);
        double eqt = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
        double decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) - 0.006758 * Math.cos(2 * g)
                + 0.000907 * Math.sin(2 * g) - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
        double la = Math.toRadians(lat);
        double cosH = Math.cos(Math.toRadians(90.833)) / (Math.cos(la) * Math.cos(decl)) - Math.tan(la) * Math.tan(decl);
        if (cosH > 1 || cosH < -1) return null;
        double ha = Math.toDegrees(Math.acos(cosH));
        double tz = (c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / 60000.0;
        int rise = (int) Math.round(720 - 4 * (lon + ha) - eqt + tz), set = (int) Math.round(720 - 4 * (lon - ha) - eqt + tz);
        return new int[]{((rise % 1440) + 1440) % 1440, ((set % 1440) + 1440) % 1440};
    }

    /** Amanecer y atardecer de hoy si el modo automático los usa y ya hay ubicación; si no, null (horas fijas). */
    int[] sunToday() {
        if (!prefs.getBoolean("auto_sun", false) || Double.isNaN(sunLat)) return null;
        return sunTimes(sunLat, sunLon, Calendar.getInstance());
    }

    /** Modo automático: ¿estamos en el horario oscuro? (por defecto de 6 p. m. a 6 a. m., como siempre). */
    private boolean darkHours() {
        // #36 (RGalindo2004): pantallas que bajan el brillo al prender las luces → oscuro con poco brillo.
        // Si la pantalla no informa su brillo, siguen las horas fijas.
        if (prefs.getBoolean("auto_bright", false)) {
            int b = brightnessPct();
            if (b >= 0) {
                int thr = prefs.getInt("bright_dark", 40);
                // 5 puntos de margen para volver a claro: el brillo automático de algunas pantallas oscila
                if (brightDark == null) brightDark = b < thr;
                else if (brightDark && b >= thr + 5) brightDark = false;
                else if (!brightDark && b < thr) brightDark = true;
                return brightDark;
            }
        }
        Calendar c = Calendar.getInstance();
        int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int a = prefs.getInt("dark_start", 18 * 60), b = prefs.getInt("dark_end", 6 * 60);
        int[] sun = sunToday();
        if (sun != null) { a = sun[1]; b = sun[0]; }
        if (a == b) return false;
        return a < b ? (m >= a && m < b) : (m >= a || m < b);
    }

    Boolean brightDark;

    /** Brillo de la pantalla en % (0–100), o -1 si la pantalla no lo informa. */
    int brightnessPct() {
        try {
            int v = android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, -1);
            if (v < 0) return -1;
            return Math.min(100, Math.round(v * 100f / 255f));
        } catch (Throwable e) { return -1; }
    }

    /** Cambió el brillo: en «Auto · Brillo de la pantalla» se revisa el tema enseguida (con 0,8 s de espera). */
    private final android.database.ContentObserver brightObs = new android.database.ContentObserver(new Handler(android.os.Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) {
            try {
                if (prefs == null || root == null || !themeUses("auto") || !prefs.getBoolean("auto_bright", false)) return;
                h.removeCallbacks(brightApply);
                h.postDelayed(brightApply, 800);
            } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    };

    private final Runnable brightApply = new Runnable() { public void run() {
        try {
            int was = themeKey();
            applyTheme();
            if (was != themeKey()) { applyAccent(); rebuild(); }
            else if (settingsView != null && settingsCat == C_LOOK) showSettings(settingsCat);   // «Brillo actual» al día
        } catch (Throwable e) { Guard.log("Tema por brillo: " + e); }
    }};

    /** Modo «Sistema»: sigue el modo oscuro de la pantalla (algunas lo activan al encender las luces del carro). */
    boolean systemNight() {
        int l = fytLights();   // FYT: las luces del carro (car_mode); las demás pantallas, el modo oscuro de Android
        if (l >= 0) return l == 1;
        try {
            return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable e) { return false; }
    }

    /** Hora del día (minutos) con el formato elegido en Ajustes → Reloj. */
    String fmtMinutes(int m) {
        String fmt = prefs.getString("clock", "auto");
        boolean h24 = "24".equals(fmt) || ("auto".equals(fmt) && android.text.format.DateFormat.is24HourFormat(this));
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, m / 60);
        c.set(Calendar.MINUTE, m % 60);
        return I18n.sdf(h24 ? "HH:mm" : "h:mm a").format(c.getTime());
    }

    void askDarkTime(final String key, int def, String title) {
        int cur = prefs.getInt(key, def);
        String fmt = prefs.getString("clock", "auto");
        boolean h24 = "24".equals(fmt) || ("auto".equals(fmt) && android.text.format.DateFormat.is24HourFormat(this));
        pickTime(title, cur, h24, new IntCb() { public void on(int minutes) {
            prefs.edit().putInt(key, minutes).apply();
            int was = themeKey();
            applyThemeNow();   // horario elegido a mano: sin espera
            if (was != themeKey()) { applyAccent(); rebuild(); }
            showSettings(settingsCat);
        }});
    }

    interface LongCb { void on(long v); }

    /**
     * Columna «▲ valor ▼» para elegir un número con el dedo (ventanas de hora y fecha, 2.21). Mantener presionado
     * repite. Reemplaza a los selectores del sistema, que cambian con cada versión de Android y no siguen el tema.
     */
    private LinearLayout stepper(final Runnable up, final Runnable down, TextView value, float w) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        for (int k = 0; k < 2; k++) {
            final Runnable act = k == 0 ? up : down;
            final FrameLayout b = circleIcon("chevron_right", 50, 26, BTN);
            b.getChildAt(0).setRotation(k == 0 ? -90 : 90);
            b.setOnTouchListener(new View.OnTouchListener() {
                final Runnable rep = new Runnable() { public void run() {
                    if (b.getWindowToken() == null) return;   // la ventana se cerró con el dedo puesto
                    act.run();
                    h.postDelayed(this, 110);
                }};
                public boolean onTouch(View v, MotionEvent e) {
                    int a = e.getActionMasked();
                    if (a == MotionEvent.ACTION_DOWN) { act.run(); h.postDelayed(rep, 450); v.setAlpha(0.6f); }
                    else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { h.removeCallbacks(rep); v.setAlpha(1f); }
                    return true;
                }
            });
            if (k == 1) col.addView(value, new LinearLayout.LayoutParams((int) (w * s), (int) (58 * s)));
            col.addView(b, new LinearLayout.LayoutParams((int) (50 * s), (int) (50 * s)));
        }
        return col;
    }

    /** Ventana para elegir una hora del día (devuelve los minutos desde la medianoche). Los minutos van de 5 en 5. */
    private void pickTime(String title, int minutes, final boolean h24, final IntCb cb) {
        final int[] v = {Math.max(0, Math.min(23, minutes / 60)), Math.max(0, Math.min(55, (minutes % 60) / 5 * 5))};
        final TextView hv = tv("", 34, TEXT, true), mv = tv("", 34, TEXT, true);
        hv.setGravity(Gravity.CENTER);
        mv.setGravity(Gravity.CENTER);
        final Runnable show = new Runnable() { public void run() {
            hv.setText(h24 ? String.format(Locale.US, "%02d", v[0]) : ((v[0] + 11) % 12 + 1) + (v[0] < 12 ? " AM" : " PM"));
            mv.setText(String.format(Locale.US, "%02d", v[1]));
        }};
        show.run();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, (int) (6 * s), 0, (int) (2 * s));
        row.addView(stepper(new Runnable() { public void run() { v[0] = (v[0] + 1) % 24; show.run(); } },
            new Runnable() { public void run() { v[0] = (v[0] + 23) % 24; show.run(); } }, hv, h24 ? 110 : 170));
        TextView colon = tv(":", 34, MUTED, true);
        colon.setGravity(Gravity.CENTER);
        row.addView(colon, new LinearLayout.LayoutParams((int) (28 * s), -2));
        row.addView(stepper(new Runnable() { public void run() { v[1] = (v[1] + 5) % 60; show.run(); } },
            new Runnable() { public void run() { v[1] = (v[1] + 55) % 60; show.run(); } }, mv, 110));
        new TB(this, dlg())
            .setTitle(title)
            .setView(row)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { cb.on(v[0] * 60 + v[1]); } })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Ventana para elegir una fecha (día, mes y año) que no pase de hoy. */
    void pickDate(String title, long when, final LongCb cb) {
        final Calendar c = Calendar.getInstance();
        if (when > 0) c.setTimeInMillis(when);
        c.set(Calendar.HOUR_OF_DAY, 12);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        String[] names;
        try { names = new java.text.DateFormatSymbols(I18n.loc).getShortMonths(); } catch (Throwable e) { names = null; }
        final String[] months = names;
        final TextView dv = tv("", 32, TEXT, true), mv = tv("", 26, TEXT, true), yv = tv("", 32, TEXT, true);
        final TextView[] tvs = {dv, mv, yv};
        for (TextView t : tvs) t.setGravity(Gravity.CENTER);
        final Runnable show = new Runnable() { public void run() {
            long now = System.currentTimeMillis();
            if (c.getTimeInMillis() > now) c.setTimeInMillis(now);
            if (c.get(Calendar.YEAR) < 1990) c.set(Calendar.YEAR, 1990);
            int m = c.get(Calendar.MONTH);
            dv.setText(String.valueOf(c.get(Calendar.DAY_OF_MONTH)));
            mv.setText(months != null && m < months.length && months[m].length() > 0 ? months[m].replace(".", "") : String.valueOf(m + 1));
            yv.setText(String.valueOf(c.get(Calendar.YEAR)));
        }};
        show.run();
        final int[] fields = {Calendar.DAY_OF_MONTH, Calendar.MONTH, Calendar.YEAR};
        final float[] widths = {96, 120, 124};
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, (int) (6 * s), 0, (int) (2 * s));
        // en inglés el mes va primero (Nov 14 2026); en los demás idiomas, el día
        int[] order = "en".equals(I18n.lang) ? new int[]{1, 0, 2} : new int[]{0, 1, 2};
        for (final int i : order) {
            LinearLayout col = stepper(new Runnable() { public void run() { c.add(fields[i], 1); show.run(); } },
                new Runnable() { public void run() { c.add(fields[i], -1); show.run(); } }, tvs[i], widths[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = lp.rightMargin = (int) (6 * s);
            row.addView(col, lp);
        }
        new TB(this, dlg())
            .setTitle(title)
            .setView(row)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { cb.on(c.getTimeInMillis()); } })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    // ───────────────────────── clima ─────────────────────────

    void maybeWeather() {
        if (!prefs.getBoolean("weather_on", true) || Double.isNaN(wLat)) { showWeather(); return; }
        if (SystemClock.elapsedRealtime() - weatherAt < 30 * 60 * 1000L && weatherNow != null) return;
        weatherAt = SystemClock.elapsedRealtime();
        Weather.fetch(this, wLat, wLon, new Weather.Listener() {
            public void onWeather(final Weather.Now n, String err) {
                h.post(new Runnable() { public void run() {
                    if (n != null) weatherNow = n;
                    // sin datos, o con el pronóstico guardado (#46): reintenta en 5 min para traer el de internet
                    if (n == null || n.cachedAt > 0) weatherAt = SystemClock.elapsedRealtime() - 25 * 60 * 1000L;
                    showWeather();
                }});
            }
        });
    }

    void refreshWeatherNow() { weatherAt = 0; weatherNow = null; maybeWeather(); }

    private void showWeather() {
        tarjetas.showPanelWeather();
        if (ppanel != null) ppanel.refreshCards();
        if (weatherBox == null) return;
        if (!prefs.getBoolean("weather_on", true) || weatherNow == null) { weatherBox.setVisibility(View.GONE); return; }
        weatherBox.setVisibility(View.VISIBLE);
        weatherIc.setImageBitmap(asset("ic/" + Weather.icon(weatherNow.code, weatherNow.day) + ".png"));
        weatherTv.setText(Math.round(weatherNow.temp) + "°" + weatherNow.unit);
        weatherCityTv.setText(weatherNow.city != null ? weatherNow.city : I18n.t(Weather.describe(weatherNow.code)));
    }

    // ───────────────────────── panel de ajustes ─────────────────────────

    interface IntCb { void on(int i); }

    // 2.20: Ajustes reordenados (Andrés): cada opción en el apartado donde uno la busca
    static final String[] CAT_NAMES = {"Volver al inicio", "Tu vehículo", "Mantenimientos", "Pantalla de inicio", "Barra de apps", "Apariencia",
        "Conexión", "Mapa y clima", "Música", "Sistema", "Acerca de", "Personalización", "Asistente de voz"};
    static final String[] CAT_ICONS = {"arrow_back", "directions_car", "car_repair", "dehaze", "apps", "palette", "usb", "map", "music_note", "tune", "info", "star", "mic"};
    static final int C_VEHICLE = 1, C_MAINT = 2, C_HOME = 3, C_DOCK = 4, C_LOOK = 5, C_CONN = 6, C_MAP = 7, C_MUSIC = 8, C_SYS = 9, C_ABOUT = 10,
        C_STYLE = 11, C_VOZ = 12;
    /** Orden en pantalla (los números de categoría no cambian: los usan los ganchos de prueba «ajustes:N»). */
    // 2.42 (Bloque 28): en tres grupos: Pantalla · Tu carro · iGARAGE
    static final int[] CAT_ORDER = {0, C_STYLE, C_LOOK, C_HOME, C_DOCK, C_VEHICLE, C_MAINT, C_MAP, C_MUSIC, C_VOZ, C_CONN, C_SYS, C_ABOUT};
    /** Título del grupo que empieza en esta categoría (barra lateral de Ajustes), o null. */
    static String catGroup(int c) { return c == C_STYLE ? "Pantalla" : c == C_VEHICLE ? "Tu carro" : c == C_SYS ? "iGARAGE" : null; }

    android.widget.ScrollView settingsScroll;
    private int settingsScrollCat = -1;
    private String settingsScrollSub = "";
    private int settingsPendingY = -1;   // posición por restaurar en una página que aún no se ha acomodado

    void closeSettings() {
        settingsCat = -1;
        styleTab = -1;
        styleFlip.clear();
        settingsSub = null;
        Obd.removeListener(obdSettingsL);
        settingsScroll = null; settingsScrollCat = -1; settingsPendingY = -1;
        if (settingsView != null) { root.removeView(settingsView); settingsView = null; }
        if (board != null) board.setVisibility(View.VISIBLE);
    }

    void showSettings(int cat) {
        float keep = s;
        s = uiS;
        try { showSettings0(cat); } finally { s = keep; }
    }

    private void showSettings0(int cat) {
        if (cat == 0) { closeSettings(); return; }
        if (cat != C_VEHICLE) settingsSub = null;
        // entrada animada solo al abrir Ajustes o al cambiar de sección (no al redibujar por un cambio de valor)
        final boolean enter = settingsView == null || settingsCat != cat;
        Obd.removeListener(obdSettingsL);
        obdLive.clear();
        // al cambiar un ajuste se redibuja la página: que se quede donde estaba, no que vuelva arriba
        // (algunos ajustes redibujan dos veces seguidas: la segunda vez la página anterior aún no se acomodó y su
        // posición sigue pendiente; se usa esa y no un 0)
        String subKey = settingsSub == null ? "" : settingsSub;
        final int keepY = settingsScroll == null || settingsScrollCat != cat || !subKey.equals(settingsScrollSub) ? 0
                : settingsPendingY >= 0 ? settingsPendingY : settingsScroll.getScrollY();
        settingsPendingY = keepY > 0 ? keepY : -1;
        settingsCat = cat;
        if (settingsView != null) root.removeView(settingsView);
        settingsView = new FrameLayout(this);
        settingsView.setBackgroundColor(BG);
        settingsView.setClickable(true);
        root.addView(settingsView, new FrameLayout.LayoutParams(-1, -1));
        // la pantalla de inicio no se dibuja detrás de los Ajustes: en algunas pantallas (Picanto, Android 4.2) se
        // colaba un borde de las tarjetas a través del fondo, y además ahorra trabajo mientras los Ajustes están abiertos
        if (board != null) board.setVisibility(View.INVISIBLE);

        FrameLayout panel = new FrameLayout(this);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int) ((vertical ? 720 : 1024) * s), (int) ((vertical ? boardH : 600) * s));
        plp.gravity = Gravity.CENTER;
        settingsView.addView(panel, plp);

        if (vertical) settingsTabs(panel, cat);
        else {
        // barra lateral
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding((int) (10 * s), (int) (12 * s), (int) (10 * s), (int) (12 * s));
        android.widget.ScrollView sideSc = new android.widget.ScrollView(this);
        sideSc.setVerticalScrollBarEnabled(false);
        sideSc.setBackground(round(CARD, 20));
        sideSc.addView(side, new FrameLayout.LayoutParams(-1, -2));
        place(panel, sideSc, 16, 16, 240, 568);
        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding((int) (8 * s), 0, 0, (int) (8 * s));
        ImageView logo = new ImageView(this);
        logo.setImageBitmap(asset("logo.png"));
        brand.addView(logo, new LinearLayout.LayoutParams((int) (30 * s), (int) (30 * s)));
        TextView bt = tv("iGARAGE", 18, TEXT, true);
        bt.setPadding((int) (10 * s), 0, 0, 0);
        brand.addView(bt);
        side.addView(brand);
        for (int k = 0; k < CAT_ORDER.length; k++) {
            final int i = CAT_ORDER[k];
            final int idx = i;
            boolean sel = i == cat;
            String grp = catGroup(i);
            if (grp != null) {
                TextView gt = tv("", 10.5f, MUTED, true);
                gt.setText("iGARAGE".equals(grp) ? "iGARAGE" : I18n.t(grp).toUpperCase(I18n.loc));
                gt.setPadding((int) (12 * s), (int) (6 * s), 0, (int) (3 * s));
                side.addView(gt);
            }
            LinearLayout it = new LinearLayout(this);
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding((int) (12 * s), 0, (int) (8 * s), 0);
            if (sel) it.setBackground(round(RED_DARK, 12));
            Personalizacion.pressFx(it, 12 * s);
            ImageView ic = icon(CAT_ICONS[i], 20);
            if (sel) ic.setColorFilter(RED);
            else if (ICON == 0xFFFFFFFF) ic.setAlpha(0.7f);
            it.addView(ic, new LinearLayout.LayoutParams((int) (20 * s), (int) (20 * s)));
            TextView lt = tv(CAT_NAMES[i], 14, sel ? RED : SOFT, sel);
            lt.setPadding((int) (12 * s), 0, 0, 0);
            it.addView(lt);
            // un poco más bajas desde la 2.42 para que quepan los títulos de los grupos
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, (int) (35 * s));
            ilp.bottomMargin = (int) (2 * s);
            if (sel) {   // la sección elegida: una franja del color de acento a la izquierda que crece al entrar
                FrameLayout wrap = new FrameLayout(this);
                wrap.addView(it, new FrameLayout.LayoutParams(-1, -1));
                View bar = new View(this);
                bar.setBackground(round(RED, 2));
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams((int) (3.5f * s), (int) (20 * s));
                blp.gravity = Gravity.CENTER_VERTICAL | Gravity.LEFT;
                blp.leftMargin = (int) (2 * s);
                wrap.addView(bar, blp);
                if (enter) { bar.setScaleY(0f); bar.animate().scaleY(1f).setDuration(260).setStartDelay(60)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start(); }
                side.addView(wrap, ilp);
            } else side.addView(it, ilp);
            if (i == 0) {
                View d = new View(this);
                d.setBackgroundColor(BTN);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, (int) s));
                dl.topMargin = (int) (2 * s);
                dl.bottomMargin = (int) (8 * s);
                side.addView(d, dl);
            }
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { settingsSub = null; showSettings(idx); }
            });
        }
        }

        // contenido
        // La posición anterior se pone durante el acomodo (onLayout), antes del primer dibujo: si se pusiera después
        // (con post), se vería un cuadro con la página arriba y luego el salto a su sitio (un parpadeo).
        final android.widget.ScrollView sc = new android.widget.ScrollView(this) {
            private boolean restored = keepY <= 0;
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                if (!restored && getChildCount() > 0 && getChildAt(0).getHeight() > 0) {
                    restored = true;
                    scrollTo(0, keepY);   // ScrollView lo limita solo si la página quedó más corta
                    if (settingsScroll == this) settingsPendingY = -1;
                }
            }
        };
        sc.setVerticalScrollBarEnabled(false);
        if (vertical) place(panel, sc, 16, 84, 688, boardH - 96);
        else place(panel, sc, 272, 16, 736, 568);
        settingsScroll = sc; settingsScrollCat = cat; settingsScrollSub = subKey;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding((int) (8 * s), (int) (6 * s), (int) (8 * s), (int) (24 * s));
        sc.addView(body, new FrameLayout.LayoutParams(-1, -2));
        if (cat == C_VEHICLE && settingsSub != null) escaner.obdHeader(body);
        else {
        TextView title = tv(CAT_NAMES[cat], 24, TEXT, true);
        title.setPadding((int) (4 * s), 0, 0, (int) (14 * s));
        body.addView(title);
        }

        switch (cat) {
            case C_VEHICLE: if (settingsSub != null) escaner.obdPage(body, settingsSub); else personalizar.catVehicle(body); break;
            case C_MAINT: personalizar.catMaint(body); break;
            case C_HOME: personalizar.catHome(body); break;
            case C_DOCK: personalizar.catDock(body); break;
            case C_LOOK: personalizar.catLook(body); break;
            case C_CONN: personalizar.catConnection(body); break;
            case C_MAP: personalizar.catMapWeather(body); break;
            case C_MUSIC: personalizar.catMusic(body); break;
            case C_VOZ: personalizar.catVoz(body); break;
            case C_SYS: personalizar.catSystem(body); break;
            case C_ABOUT: bienvenida.catAbout(body); break;
            case C_STYLE: personalizar.catStyle(body); break;
        }
        if (enter && keepY <= 0) {   // las tarjetas entran una tras otra, subiendo un poco
            android.view.animation.DecelerateInterpolator di = new android.view.animation.DecelerateInterpolator(1.8f);
            for (int i = 0; i < body.getChildCount(); i++) {
                View v = body.getChildAt(i);
                v.setAlpha(0f);
                v.setTranslationY(16 * s);
                v.animate().alpha(1f).translationY(0f).setDuration(280).setStartDelay(Math.min(i, 12) * 30L).setInterpolator(di).start();
            }
        }
    }

    /** Ajustes en vertical: las categorías van arriba, en una fila que se desliza, con la elegida a la vista. */
    private void settingsTabs(FrameLayout panel, final int cat) {
        final LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        final View[] chosen = new View[1];
        for (int k = 0; k < CAT_ORDER.length; k++) {
            final int i = CAT_ORDER[k];
            final int idx = i;
            boolean sel = i == cat;
            LinearLayout it = new LinearLayout(this);
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding((int) (14 * s), 0, (int) (16 * s), 0);
            it.setBackground(round(sel ? RED_DARK : CARD, 16));
            ImageView ic = icon(CAT_ICONS[i], 20);
            if (sel) ic.setColorFilter(RED);
            else if (ICON == 0xFFFFFFFF) ic.setAlpha(0.7f);
            it.addView(ic, new LinearLayout.LayoutParams((int) (20 * s), (int) (20 * s)));
            if (i > 0) {   // «Volver al inicio» es solo la flecha
                TextView lt = tv(CAT_NAMES[i], 14, sel ? RED : SOFT, sel);
                lt.setPadding((int) (10 * s), 0, 0, 0);
                it.addView(lt);
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-2, (int) (48 * s));
            ilp.rightMargin = (int) (8 * s);
            tabs.addView(it, ilp);
            if (sel) chosen[0] = it;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { settingsSub = null; showSettings(idx); }
            });
        }
        // la categoría elegida se deja a la vista durante el acomodo, antes de dibujar (sin salto)
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this) {
            private boolean placed;
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                if (!placed && chosen[0] != null && chosen[0].getWidth() > 0) {
                    placed = true;
                    scrollTo(Math.max(0, chosen[0].getLeft() - (getWidth() - chosen[0].getWidth()) / 2), 0);
                }
            }
        };
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tabs, new FrameLayout.LayoutParams(-2, -1));
        place(panel, hs, 16, 18, 688, 52);
    }

    // ── piezas de diseño ──

    // ───────────────────────── Personalización (2.24, Bloque 14) ─────────────────────────
    // Temas gratis: aplican con un toque combinaciones de lo que ya existe en Ajustes. No guardan nada propio:
    // el tema «en uso» es el que coincide con los ajustes actuales (si el usuario cambia algo, ninguno queda marcado).

    static final class FreeTheme {
        final String name, descH, descV, corner; final boolean car, left, gauge, compact, panel;
        /** corner: esquina del velocímetro sobre el mapa (bl/br) cuando no hay tarjeta del vehículo; panel: conexión abierta. */
        FreeTheme(String name, String descH, String descV, boolean car, boolean left, boolean gauge, String corner,
                  boolean compact, boolean panel) {
            this.name = name; this.descH = descH; this.descV = descV; this.car = car; this.left = left; this.gauge = gauge;
            this.corner = corner; this.compact = compact; this.panel = panel;
        }
    }

    // Cada tema fija todo lo que se ve en su miniatura (lado de la música, velocímetro y su esquina, lado del botón del
    // navegador, panel de conexión y barra), para que la miniatura y la descripción coincidan con lo que se aplica.
    static final FreeTheme[] FREE_THEMES = {
        new FreeTheme("Clásico",
            "Vehículo a la izquierda, mapa en el centro y música a la derecha",
            "Mapa arriba; debajo, vehículo a la izquierda y música a la derecha",
            true, false, false, null, false, true),
        new FreeTheme("Música a la izquierda",
            "Música a la izquierda, mapa en el centro y vehículo a la derecha",
            "Mapa arriba; debajo, música a la izquierda y vehículo a la derecha",
            true, true, false, null, false, true),
        new FreeTheme("Mapa amplio",
            "Sin tarjeta del vehículo: mapa más ancho, velocímetro abajo a la izquierda y música a la derecha",
            "Sin tarjeta del vehículo: mapa más alto con el velocímetro abajo a la izquierda y la música a lo ancho",
            false, false, true, "bl", false, true),
        new FreeTheme("Minimalista",
            "Música a la izquierda, velocímetro abajo a la derecha, panel de conexión plegado y barra compacta",
            "Mapa casi completo: velocímetro abajo a la derecha, panel de conexión plegado, música a lo ancho y barra compacta",
            false, true, true, "br", true, false),
    };

    /** Vista previa elegida en Personalización: -1 = la orientación actual, 0 = horizontal, 1 = vertical. */
    int stylePreview = -1;
    boolean stylePreviewFor;

    // (vive en Personalizacion.java)

    /** Pestaña de Personalización (2.42): -1 = la del tema en uso, 0 = gratis, 1 = premium. */
    int styleTab = -1;
    /** Temas premium cuya miniatura se está viendo en el otro modo (claro u oscuro) con su selector. */
    final java.util.HashSet<String> styleFlip = new java.util.HashSet<String>();

    static final int REQ_STORAGE = 79, REQ_STORAGE_W = 80, REQ_VIDEO = 85;

    /** El selector de videos abierto (para los ganchos de prueba). */
    VideoPicker videoPicker;

    static final int REQ_MAP_DOC = 88, REQ_VIDEO_TREE = 89;
    /** «Agregar carpeta…» se pidió desde «Elegir video»: al volver, se abre otra vez en esa carpeta. */
    boolean videoTreeFromPicker;

    // ───────────────────────── copia de seguridad (2.21) ─────────────────────────
    // Idea de ashoksoft (Reddit): su pantalla hay que restablecerla de fábrica cada tanto y perdía el cambio de aceite,
    // el seguro y los mantenimientos. Todo va a un archivo en la memoria de la pantalla o en una USB; nada a la nube.

    static final int REQ_BACKUP_W = 81, REQ_BACKUP_R = 82, REQ_BACKUP_CREATE = 83, REQ_BACKUP_OPEN = 84;

    // (vive en Copias.java)
    final Runnable autoBackup = new Runnable() { public void run() {
        copias.backupDue = 0;
        if (!prefs.getBoolean("backup_auto", false)) return;
        new Thread(new Runnable() { public void run() {
            if (Backup.auto(Main.this) > 0) prefs.edit().putLong("backup_last", System.currentTimeMillis()).apply();
        }}).start();
    }};
    private final SharedPreferences.OnSharedPreferenceChangeListener backupWatch = new SharedPreferences.OnSharedPreferenceChangeListener() {
        public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
            if (key == null || Backup.skip(key) || !sp.getBoolean("backup_auto", false)) return;
            long delay = "odo_gps_m".equals(key) ? 30 * 60000L : 8000L, due = SystemClock.uptimeMillis() + delay;
            if (copias.backupDue != 0 && copias.backupDue <= due) return;   // ya hay una programada para antes
            copias.backupDue = due;
            h.removeCallbacks(autoBackup);
            h.postDelayed(autoBackup, delay);
        }
    };

    // ───────────────────────── app al encender (2.21, #15) ─────────────────────────

    static boolean bootAppDone;

    /**
     * Abre la app elegida un momento y vuelve al inicio. Solo al encender la pantalla (los primeros minutos desde
     * que arrancó Android): si iGARAGE se reinicia más tarde (una actualización, un cierre) no se abre nada.
     */
    // ───────────────────────── bienvenida (2.38, #80 + #48) ─────────────────────────

    Welcome welcome;
    Welcome.Voice welcomeVoice;

    // (vive en Bienvenida.java)
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { bienvenida.screenOffAt = SystemClock.elapsedRealtime(); return; }
            if (bienvenida.screenOffAt > 0 && SystemClock.elapsedRealtime() - bienvenida.screenOffAt > 5 * 60000L && hasWindowFocus()) {
                if (bienvenida.welcomeOn()) bienvenida.showWelcome(-1);
                bienvenida.runBootApp(1500);
            }
            bienvenida.screenOffAt = 0;
        }
    };

    // (vive en Actualizaciones.java)

    // ───────────────────────── apps ─────────────────────────

    private HashMap<ResolveInfo, String> appLabels;

    void loadApps() {
        List<ResolveInfo> apps = new ArrayList<ResolveInfo>();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        final PackageManager pm = getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            if (!getPackageName().equals(r.activityInfo.packageName)) apps.add(r);
        }
        final HashMap<ResolveInfo, String> labels = new HashMap<ResolveInfo, String>();
        for (ResolveInfo r : apps) labels.put(r, String.valueOf(r.loadLabel(pm)));
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            public int compare(ResolveInfo a, ResolveInfo b) {
                return labels.get(a).compareToIgnoreCase(labels.get(b));
            }
        });
        appLabels = labels;
        catalog = apps;
    }

    // Compartir las consultas repetidas de Android Auto y CarPlay solo
    // durante el refresco actual. Fuera de él se consulta Android de nuevo.
    private HashMap<String, Boolean> projectionPackages;

    boolean installed(String pkg) {
        if (projectionPackages == null) return checkInstalled(pkg);
        Boolean found = projectionPackages.get(pkg);
        if (found == null) projectionPackages.put(pkg, found = checkInstalled(pkg));
        return found;
    }

    private boolean checkInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    void refreshStates() {
        if (navSearchBtn != null) {
            boolean showGo = prefs.getBoolean("map_live", true) && "internal".equals(prefs.getString("nav_app", null));
            navSearchBtn.setVisibility(showGo ? View.VISIBLE : View.GONE);
        }
        if (aaBtnTv == null && cpSubTv == null) return;
        projectionPackages = new HashMap<String, Boolean>();
        try { refreshProjection(); }
        finally { projectionPackages = null; }
        updatePlayIcon();
    }

    private void refreshProjection() {
        String nat = aaBtnTv != null || !prefs.contains("carplay") ? nativeProjectionApp() : null;
        if (aaBtnTv != null) {   // 2.18: con «Solo CarPlay» no hay botón de Android Auto
            String aaSaved = prefs.getString("aa", null);
            String chosen = prefs.getString("conn_app", null);
            if (aaSaved != null) aaBtnTv.setText(labelOf(aaSaved));
            else if (chosen != null && installed(chosen)) aaBtnTv.setText(labelOf(chosen));
            else if (inicioPred.connCandidates().size() > 1) aaBtnTv.setText(I18n.t("Toca para elegir"));
            else if (nat != null) aaBtnTv.setText(labelOf(nat));
            else if (installed(PKG_HUR)) aaBtnTv.setText("Open Headunit · USB");
            else aaBtnTv.setText(I18n.t("Toca para instalar"));
        }
        String cpApp = prefs.getString("carplay", nat);
        if (cpSubTv != null) cpSubTv.setText(cpApp != null ? labelOf(cpApp) : I18n.t("Pantalla o adaptador"));
    }

    ResolveInfo find(String labelKeys, String pkgKeys) {
        PackageManager pm = getPackageManager();
        if (labelKeys.length() > 0) {
            for (String k : labelKeys.split("\\|")) {
                for (ResolveInfo r : apps) {
                    String label = appLabels == null ? null : appLabels.get(r);
                    String l = (label != null ? label : String.valueOf(r.loadLabel(pm))).toLowerCase(ES);
                    if (k.length() <= 2 ? l.equals(k) || l.startsWith(k + " ") : l.contains(k)) return r;
                }
            }
        }
        if (pkgKeys.length() > 0) {
            for (String k : pkgKeys.split("\\|")) {
                for (ResolveInfo r : apps) {
                    if (r.activityInfo.packageName.toLowerCase(ES).contains(k)) return r;
                }
            }
        }
        return null;
    }

    boolean launchSaved(String key) {
        String c = prefs.getString(key, null);
        if (c == null) return false;
        try {
            ComponentName cn0 = ComponentName.unflattenFromString(c);
            if (cn0 != null) markUsed(cn0.getPackageName());
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(ComponentName.unflattenFromString(c));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            return true;
        } catch (Exception e) {
            prefs.edit().remove(key).apply();
            return false;
        }
    }

    void launch(ResolveInfo r) {
        if (youtube.intercept(r.activityInfo.packageName)) { markUsed(r.activityInfo.packageName); return; }
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
            markUsed(r.activityInfo.packageName);
        } catch (Exception e) {
            toast("No se pudo abrir la app");
        }
    }

    // ── orden del cajón (2.22, #27): A-Z (como siempre), Z-A, usadas o instaladas recientemente, o a mano ──

    static final String[] APP_ORDERS = {"az", "za", "used", "installed", "manual"};
    static final String[] APP_ORDER_NAMES = {"A-Z", "Z-A", "Usadas recientemente", "Instaladas recientemente", "A mano"};

    /** Anota cuándo se abrió una app desde iGARAGE (para «Usadas recientemente»; se guardan las últimas 60). */
    private void markUsed(String pkg) {
        if (pkg == null) return;
        java.util.LinkedHashMap<String, Long> m = usedApps();
        m.remove(pkg);
        m.put(pkg, System.currentTimeMillis());
        StringBuilder b = new StringBuilder();
        int skip = Math.max(0, m.size() - 60), n = 0;
        for (java.util.Map.Entry<String, Long> e : m.entrySet()) {
            if (n++ < skip) continue;
            if (b.length() > 0) b.append('\n');
            b.append(e.getKey()).append('\t').append(e.getValue());
        }
        prefs.edit().putString("app_used", b.toString()).apply();
    }

    private java.util.LinkedHashMap<String, Long> usedApps() {
        java.util.LinkedHashMap<String, Long> m = new java.util.LinkedHashMap<String, Long>();
        for (String l : prefs.getString("app_used", "").split("\n")) {
            int t = l.indexOf('\t');
            if (t <= 0) continue;
            try { m.put(l.substring(0, t), Long.parseLong(l.substring(t + 1))); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        return m;
    }

    java.util.List<String> manualOrder() {
        java.util.List<String> out = new ArrayList<String>();
        for (String k : prefs.getString("apps_manual", "").split("\n")) if (k.length() > 0) out.add(k);
        return out;
    }

    void saveManual(java.util.List<ResolveInfo> list) {
        StringBuilder b = new StringBuilder();
        for (ResolveInfo r : list) { if (b.length() > 0) b.append('\n'); b.append(Cajon.compKey(r)); }
        prefs.edit().putString("apps_manual", b.toString()).putString("apps_order", "manual").apply();
    }

    /** Ordena la lista del cajón (llega en A-Z). Lo que no tenga dato (nunca abierta, fuera del orden a mano) va al final en A-Z. */
    void sortApps(java.util.List<ResolveInfo> list) {
        String o = prefs.getString("apps_order", "az");
        if ("za".equals(o)) { Collections.reverse(list); return; }
        final HashMap<ResolveInfo, Long> key = new HashMap<ResolveInfo, Long>();
        if ("used".equals(o)) {
            java.util.LinkedHashMap<String, Long> u = usedApps();
            for (ResolveInfo r : list) { Long t = u.get(r.activityInfo.packageName); key.put(r, t != null ? -t : 0L); }
        } else if ("installed".equals(o)) {
            PackageManager pm = getPackageManager();
            for (ResolveInfo r : list) {
                long t = 0;
                try { t = pm.getPackageInfo(r.activityInfo.packageName, 0).firstInstallTime; } catch (Throwable ignored) { Guard.soft(ignored); }
                key.put(r, -t);
            }
        } else if ("manual".equals(o)) {
            java.util.List<String> m = manualOrder();
            for (ResolveInfo r : list) { int ix = m.indexOf(Cajon.compKey(r)); key.put(r, ix >= 0 ? (long) ix - 100000 : 0L); }
        } else return;
        final HashMap<ResolveInfo, Integer> az = new HashMap<ResolveInfo, Integer>();
        for (int i = 0; i < list.size(); i++) az.put(list.get(i), i);
        Collections.sort(list, new Comparator<ResolveInfo>() {
            public int compare(ResolveInfo a, ResolveInfo b) {
                int c = key.get(a).compareTo(key.get(b));
                return c != 0 ? c : az.get(a).compareTo(az.get(b));
            }
        });
    }

    // 2.47: con «Volver a iGARAGE al tocar Inicio», abrir el launcher de fábrica desde iGARAGE sí se respeta
    @Override public void startActivity(Intent intent) { NotifArt.noteLaunch(intent); super.startActivity(intent); }
    @Override public void startActivity(Intent intent, Bundle options) { NotifArt.noteLaunch(intent); super.startActivity(intent, options); }

    boolean launchPkg(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Ajustes del equipo. En pantallas con Android 10 o más nuevo, la marca suele traer su propia app de ajustes
     * (la que muestra su launcher) y deja los Ajustes de Android ocultos y sin adaptar. Abrir esos Ajustes ocultos
     * dejó en negro una TS10 con Android 14 (todas las apps y la cámara en negro hasta reiniciar), así que en esas
     * pantallas se abre la app de ajustes de la marca; los Ajustes de Android solo si el launcher de fábrica los
     * muestra. En Android 4–9 se mantiene como siempre.
     */
    void openSystemSettings() {
        PackageManager pm = getPackageManager();
        ResolveInfo vendor = null;
        int best = 0;
        boolean aospVisible = false;
        for (ResolveInfo r : apps) {
            String pkg = r.activityInfo.packageName;
            if ("com.android.settings".equals(pkg)) { aospVisible = true; continue; }
            String l = String.valueOf(r.loadLabel(pm)).toLowerCase(ES).trim();
            String pl = pkg.toLowerCase(ES);
            if (pl.contains("bluetooth") || l.contains("bluetooth") || l.contains("wifi") || l.contains("wi-fi")) continue;
            int score = 0;
            if (l.equals("ajustes") || l.equals("configuración") || l.equals("configuracion") || l.equals("settings")
                    || l.equals("setting") || l.equals("设置") || l.equals("car settings") || l.equals("carsetting")
                    || l.equals("ajustes del coche") || l.equals("ajustes del vehículo") || l.equals("ajustes del carro")) score = 3;
            else if (pl.contains("carsetting") || pl.contains("car.setting") || pl.endsWith(".settings") || pl.endsWith(".setting")) score = 2;
            else if (l.startsWith("ajustes") || l.startsWith("configuraci") || l.contains("settings") || pl.contains("setting")) score = 1;
            if (score > best) { best = score; vendor = r; }
        }
        if (SDK >= 29) {
            if (vendor != null) { launch(vendor); return; }
            if (!aospVisible) {
                toast("Elige la app de ajustes de tu pantalla");
                inicioPred.pickFor("settings", "Ajustes");
                return;
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable e) {
            toast("No se pudieron abrir los ajustes");
        }
    }

    // ───────────────────────── pantalla de inicio predeterminada ─────────────────────────

    static final int REQ_HOME = 77;
    boolean homeAsked, homeFixing;

    // (vive en Cajon.java)

    // ── ícono propio de una app (cajón → dejar presionada → «Editar ícono») ──
    // El mismo para los dos temas o uno para el claro y otro para el oscuro. Se ve en el cajón y en los botones que
    // abren esa app. Ver AppIcons.

    static final int REQ_ICON = 87;   // 86 es REQ_BTEXP_CREATE (2.38)
    interface ImageCb { void on(CarPhoto.Opener o); }
    interface BmpCb { void on(Bitmap b); }
    /** Quien espera la imagen que devuelve la galería (el editor de íconos); null = nadie. */
    ImageCb iconWait;

    // ───────────────────────── Pantalla del celular (2.44, iGarage Connect) ─────────────────────────
    // El receptor (LinkServer) corre solo con el ajuste encendido. El panel (PhonePanel) va encima de cualquier tema,
    // del lado contrario al del vehículo, con su pestaña en el borde.

    PhonePanel ppanel;
    /** iGARAGE está a la vista (entre onResume y onPause). */
    boolean resumed;
    /** Un celular se conectó con iGARAGE detrás: el panel se abre al volver al frente. */
    boolean pendingPhoneOpen;

    // (vive en PantallaCelular.java)

    final PhonePanel.Host phost = new PhonePanel.Host() {
        public View backdrop() { return root; }
        public void openSettings() { showSettings(C_CONN); }
        public Bitmap qr(String text, int size) { return Actualizaciones.qrBitmap(text, size); }
        public void onClosed() {
            // Mirage Glass: la ventana vuelve a tomar el video que le prestó al panel ampliado
            if (mgLink != null) { mgLink.setActive(true); mirageUi.renderMirageLink(); }
        }
        public void cover(boolean covered) {
            if (board == null) return;
            if (covered) board.setVisibility(View.INVISIBLE);
            else if (settingsView == null) board.setVisibility(View.VISIBLE);
        }
        public boolean cardsOn() { return prefs.getBoolean("link_cards", true); }
        public Weather.Now weather() { return prefs.getBoolean("weather_on", true) ? weatherNow : null; }
        public boolean mph() { return tarjetas.useMph(); }
        public void openWeather() { tarjetas.showWeatherDetail(); }
        public Drawable slotIcon(int slot) {
            String comp = prefs.getString("link_app_" + slot, null);
            if (comp == null) return null;
            ComponentName cn = ComponentName.unflattenFromString(comp);
            return cn != null && installed(cn.getPackageName()) ? barra.appIcon(comp) : null;
        }
        public void openSlot(int slot) {
            String comp = prefs.getString("link_app_" + slot, null);
            if (comp == null) return;
            if (ppanel != null) ppanel.closeNow();
            launchComponent(comp);
        }
        public void pickSlot(final int slot) {
            carbonoUi.pickApp(I18n.t("Acceso directo"), null, null, true, new TargetCb() { public void on(String target) {
                if (target == null || !target.startsWith("app:")) return;
                prefs.edit().putString("link_app_" + slot, target.substring(4)).apply();
                if (ppanel != null) ppanel.refreshCards();
            }});
        }
        public void slotMenu(final int slot) {
            new TB(Main.this, dlg())
                .setTitle(labelOf(prefs.getString("link_app_" + slot, "")))
                .setItems(new CharSequence[]{"Cambiar la app", "Quitar el acceso"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) pickSlot(slot);
                        else { prefs.edit().remove("link_app_" + slot).apply(); if (ppanel != null) ppanel.refreshCards(); }
                    }
                })
                .show();
        }
        public boolean testBuild() { return getPackageName().endsWith(".debug"); }
    };

    // ───────────────────────── Escáner OBD-II (2.26) ─────────────────────────
    // Motor del PR #42 (Jaacern). Nada cambia en las pantallas de inicio: el vehículo se ve en un panel que se despliega
    // encima de cualquier tema (VehiclePanel) y se configura en Ajustes → Tu vehículo → Escáner OBD-II.

    VehiclePanel vpanel;

    // (vive en EscanerObd.java)
    ObdDialogs obdDlg;
    /** Subpágina de «Tu vehículo» (null = la categoría): obd, obd_conn, obd_alerts, obd_codes, obd_live, obd_ai, obd_adv. */
    String settingsSub;
    final java.util.HashMap<String, TextView> obdLive = new java.util.HashMap<String, TextView>();

    /** Alertas graves: abren el panel aunque se esté en otra cosa (una vez por alerta); también avisa a las ventanas. */
    private final Obd.Listener obdWatch = new Obd.Listener() { public void onObd() {
        if (obdDlg != null) obdDlg.onObd();
        try { aceite.odoFromObd(); } catch (Throwable ignored) { Guard.soft(ignored); }
        if (speedFromObd || !Float.isNaN(obdKmh())) showSpeed();   // velocímetro del inicio con la velocidad del escáner
        showRpm();
        java.util.HashSet<String> now = new java.util.HashSet<String>();
        boolean fresh = false;
        synchronized (Obd.alerts) {
            for (Obd.Alert a : Obd.alerts) if (a.level == Obd.CRIT) { now.add(a.key); if (!escaner.critShown.contains(a.key)) fresh = true; }
        }
        escaner.critShown.retainAll(now);
        if (!fresh || vpanel == null) return;
        // Se da por vista solo cuando el usuario la ve: con el panel abierto o en las páginas del escáner. Si llega
        // mientras está en otros ajustes, el panel se abre al volver al inicio (antes se perdía y nunca se abría).
        boolean seen = vpanel.isOpen() || (settingsView != null && settingsSub != null && settingsSub.startsWith("obd")
            && !settingsSub.startsWith("obd_guide"));
        if (!seen && escaner.obdOn() && prefs.getBoolean("obd_panel_auto", true) && settingsView == null && !isFinishing()) {
            vpanel.open();
            seen = true;
        }
        if (seen || !prefs.getBoolean("obd_panel_auto", true)) escaner.critShown.addAll(now);
    }};

    /** Mientras se ve una página del escáner en Ajustes: los valores cambian en su sitio; si cambia lo que hay, se redibuja. */
    final Obd.Listener obdSettingsL = new Obd.Listener() { public void onObd() {
        if (settingsView == null || settingsCat != C_VEHICLE) return;
        String k = escaner.obdStructure();
        if (!k.equals(escaner.obdPageKey)) { showSettings(C_VEHICLE); return; }
        for (java.util.Map.Entry<String, TextView> e : obdLive.entrySet()) {
            String v = escaner.obdLiveValue(e.getKey());
            if (v != null && !v.contentEquals(e.getValue().getText())) e.getValue().setText(v);
        }
    }};
}
