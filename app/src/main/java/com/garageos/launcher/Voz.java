package com.garageos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Asistente de voz de iGARAGE.
 * - Con internet: Xiaozhi (voz → servidor → respuesta hablada). iGARAGE se presenta como «dispositivo MCP» y le
 *   ofrece herramientas: música, volumen, navegación y estado.
 * - Sin internet (o sin activar): reconocimiento de voz de Android con comandos fijos y respuesta con TTS.
 * Botón de micrófono flotante a la derecha: tocar = hablar / terminar; mantener = ajustes del asistente;
 * arrastrar = moverlo arriba o abajo.
 */
final class Voz {
    static final int REQ_MIC = 91;
    private static final String TAG = "GarageVoz";

    static void log(String s) { Log.i(TAG, s); }

    /** Lo que iGARAGE sabe hacer y que el asistente puede pedir. Lo implementa Main. */
    /** Resultado diferido de una herramienta (p. ej. la ruta, que tarda en calcularse). */
    interface Done { void done(String result); }

    interface Car {
        void media(int keyCode);
        void openMusic();
        void openNav();
        /** done (puede ser null) recibe «true: …» con la ruta lista o «error: …»; se llama en el hilo principal. */
        void navigateTo(String destination, Done done);
        /** near: "here" (el carro), "destination" o "result" (con number, de la última búsqueda). */
        void searchPlaces(String query, String near, int number, Done done);
        /** mode: "go" (destino nuevo) o "stop" (parada en la ruta activa). */
        void choosePlace(int number, String mode, Done done);
        String nowPlaying();
        void openSettings();
        /** Abre una app instalada por su nombre (aproximado). Devuelve el nombre de la que abrió, o null. */
        String openApp(String name);
        /** Nombres de las apps instaladas, separados por coma. */
        String listApps();
        /** Tema del inicio por id (aurora, cobalto, faro, carbono, cards, cockpit, mirage, panorama) o "none". */
        boolean setHomeTheme(String id);
        /** Modo de color: dark, light, system o auto. */
        void setColorMode(String mode);
        void setBrightness(int pct);
        String weather();
        void stopNav();
        void goHome();
        /** Busca y reproduce música (canción, artista, álbum o lista) en la app de música. */
        boolean playMusic(String query);
        /** Busca videos (YouTube) o abre el selector de videos del inicio si query está vacío. */
        boolean videos(String query);
        /** Abre una sección de Ajustes de iGARAGE por nombre. */
        boolean openSettingsSection(String name);
        /** 1.12.13: temas y cuadros (self.theme.list, self.theme.set_accent, self.box.*). Resultado o "error: …". */
        String themeTool(String tool, JSONObject args) throws Exception;
    }

    private enum St { IDLE, CONNECTING, LISTENING, THINKING, SPEAKING, ACTIVATING, OFFLINE }

    private final Activity a;
    private final Car car;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final SharedPreferences sp;
    private final Xiaozhi xz;
    private final VozAudio audio = new VozAudio();
    private final float dp;
    private St st = St.IDLE;
    private MicView mic;
    private TextView bubble;
    private FrameLayout host;
    private AlertDialog actDlg;
    private boolean activating;
    private long lastHeard;
    private SpeechRecognizer sr;
    private TextToSpeech tts;
    private boolean ttsReady;
    private AudioManager.OnAudioFocusChangeListener focusL = new AudioManager.OnAudioFocusChangeListener() {
        public void onAudioFocusChange(int f) { }
    };

    Voz(Activity a, Car car) {
        this.a = a;
        this.car = car;
        this.sp = a.getSharedPreferences("voz", Context.MODE_PRIVATE);
        Ix3Face.color = sp.getString("orb_color", "theme");
        this.xz = new Xiaozhi(a);
        this.dp = a.getResources().getDisplayMetrics().density;
    }

    boolean enabled() { return sp.getBoolean("on", true); }

    /** Lo mismo que tocar el botón del asistente (gesto «voice» de un cuadro). */
    void toggle() { tap(); }

    /** Pruebas (versión .debug): llama una herramienta MCP como si la pidiera el asistente. */
    String test(String name, JSONObject args) throws Exception {
        if (ASYNC.contains(name)) {   // el mismo camino diferido que usa el asistente
            navigateAsync(new JSONObject().put("jsonrpc", "2.0").put("id", 0), name, args);
            return "navegación pedida: la respuesta sale en el registro";
        }
        return call0(name, args == null ? new JSONObject() : args);
    }

    // ───────────────────────── botón flotante ─────────────────────────

    /** Pone el botón y la burbuja de texto encima de la pantalla de inicio (después de cada build). */
    void attach(FrameLayout root) {
        if (panel != null) panel.dismiss();
        host = root;
        mic = null; bubble = null;
        final int size = (int) (50 * dp);
        mic = new MicView(a);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.LEFT);
        lp.topMargin = 0;
        root.addView(mic, lp);
        mic.setVisibility(enabled() ? View.VISIBLE : View.GONE);
        mic.setContentDescription("Asistente personal de iGARAGE");
        mic.setOnClickListener(v -> assistantPanel());
        root.post(new Runnable() { public void run() { placeMic(); } });
        // sin posición guardada: se vuelve a buscar el hueco cuando cambia lo de arriba (la hora y la fecha se llenan
        // después del primer dibujo, se cierra una ventana encima, se gira la pantalla...)
        final Runnable again = new Runnable() { public void run() { if (host == root) placeMic(); } };
        root.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            public void onGlobalLayout() {
                if (host != root || orbDrag || sp.contains("orb_x")) return;
                h.removeCallbacks(again);
                h.postDelayed(again, 250);
            }
        });
        // tocar = hablar · mantener = Ajustes → Asistente de voz · arrastrar a los lados = moverla a un hueco libre
        mic.setOnTouchListener(new View.OnTouchListener() {
            float downX, startLeft; boolean moved;
            final Runnable longPress = new Runnable() { public void run() { if (!moved) { moved = true; car.openSettings(); } } };
            public boolean onTouch(View v, android.view.MotionEvent e) {
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); startLeft = p.leftMargin; moved = false; orbDrag = true;
                        h.postDelayed(longPress, 650);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - downX) > 12 * dp) {
                            if (!moved) h.removeCallbacks(longPress);
                            moved = true;
                            p.leftMargin = (int) Math.max(0, Math.min(host.getWidth() - v.getWidth(), startLeft + e.getRawX() - downX));
                            v.setLayoutParams(p);
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        h.removeCallbacks(longPress);
                        orbDrag = false;
                        if (moved) {
                            if (host.getWidth() > 0) sp.edit().putFloat("orb_x", (p.leftMargin + v.getWidth() / 2f) / host.getWidth()).apply();
                        } else v.performClick();
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(longPress);
                        orbDrag = false;
                        return true;
                }
                return false;
            }
        });
        bubble = new TextView(a);
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(17);
        bubble.setMaxLines(4);
        bubble.setGravity(Gravity.CENTER);
        bubble.setPadding((int) (20 * dp), (int) (10 * dp), (int) (20 * dp), (int) (10 * dp));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE0101820);
        bg.setCornerRadius(20 * dp);
        bg.setStroke((int) (1 * dp), 0x553DDCC4);
        bubble.setBackground(bg);
        bubble.setVisibility(View.GONE);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.topMargin = (int) (54 * dp);
        blp.leftMargin = blp.rightMargin = (int) (120 * dp);
        root.addView(bubble, blp);
        render();
    }

    /** La esfera se está arrastrando: no recolocarla sola. */
    private boolean orbDrag;

    private void placeMic() {
        if (mic == null || host == null || host.getWidth() == 0) return;
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) mic.getLayoutParams();
        int left;
        if (sp.contains("orb_x")) {   // el usuario ya la arrastró: se respeta
            float x = sp.getFloat("orb_x", 0.5f);
            left = (int) (x * host.getWidth() - p.width / 2f);
        } else left = freeLeft(p.width);
        left = (int) Math.max(0, Math.min(host.getWidth() - p.width, left));
        if (p.leftMargin == left) return;   // sin cambio: no otra vuelta de layout
        p.leftMargin = left;
        mic.setLayoutParams(p);
    }

    /**
     * Sin posición guardada: el hueco libre de la barra de arriba más cerca del centro, para no tapar el título, la
     * hora, la fecha ni los íconos de ningún tema (mira lo que hay dibujado en la franja que ocupa la esfera).
     */
    private int freeLeft(int size) {
        int W = host.getWidth();
        int center = (W - size) / 2;
        int[] o = new int[2], q = new int[2];
        host.getLocationOnScreen(o);
        int pad = (int) (8 * dp), band = size + (int) (2 * dp);
        ArrayList<int[]> busy = new ArrayList<int[]>();
        collectBusy(host, o, q, band, W, busy);
        // candidatos: el centro y los bordes de cada cosa ocupada; gana el libre más cercano al centro
        ArrayList<Integer> cand = new ArrayList<Integer>();
        cand.add(center);
        for (int[] b : busy) { cand.add(b[0] - pad - size); cand.add(b[1] + pad); }
        int best = -1, bestD = Integer.MAX_VALUE;
        for (int c : cand) {
            if (c < pad || c + size > W - pad) continue;
            boolean free = true;
            for (int[] b : busy) if (c < b[1] + pad && c + size > b[0] - pad) { free = false; break; }
            int d = Math.abs(c - center);
            if (free && d < bestD) { best = c; bestD = d; }
        }
        return best >= 0 ? best : center;
    }

    private void collectBusy(View v, int[] o, int[] q, int band, int W, ArrayList<int[]> out) {
        if (v == mic || v == bubble || v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.05f) return;
        v.getLocationOnScreen(q);
        int top = q[1] - o[1];
        if (top >= band || top + v.getHeight() <= 0) return;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectBusy(g.getChildAt(i), o, q, band, W, out);
            return;
        }
        int l = q[0] - o[0], r = l + v.getWidth();
        if (v instanceof TextView) {   // solo lo que ocupa el texto, no todo el ancho de la vista
            TextView t = (TextView) v;
            android.text.Layout lay = t.getLayout();
            if (lay == null || t.getText().length() == 0) return;
            float a = Float.MAX_VALUE, b = -Float.MAX_VALUE;
            for (int i = 0; i < lay.getLineCount(); i++) { a = Math.min(a, lay.getLineLeft(i)); b = Math.max(b, lay.getLineRight(i)); }
            int base = l + t.getCompoundPaddingLeft() - t.getScrollX();
            l = Math.max(l, base + (int) a); r = Math.min(r, base + (int) Math.ceil(b));
            if (r <= l) return;
        } else if (v.getWidth() > W * 0.45f) return;   // fondos, mapa, líneas de adorno de todo el ancho
        out.add(new int[]{l, r});
    }

    void centerOrb() { sp.edit().remove("orb_x").apply(); placeMic(); }

    private void say(String s) {
        if (bubble == null) return;
        h.removeCallbacks(hideBubble);
        if (s == null || s.isEmpty()) { bubble.setVisibility(View.GONE); return; }
        bubble.setText(s);
        bubble.setVisibility(View.VISIBLE);
        bubble.bringToFront();
    }

    private final Runnable hideBubble = new Runnable() { public void run() { if (bubble != null) bubble.setVisibility(View.GONE); } };

    private void sayThenHide(String s, long ms) { say(s); h.postDelayed(hideBubble, ms); }

    /** Aviso hablado y escrito en la burbuja (encendido y apagado del vehículo, alertas de seguridad). */
    void announce(final String text) {
        initTts();
        if (st == St.IDLE) sayThenHide(text, 6000);
        final long until = android.os.SystemClock.uptimeMillis() + 4000;
        h.post(new Runnable() { public void run() {
            if (ttsReady) { speak(text); return; }
            if (android.os.SystemClock.uptimeMillis() < until) h.postDelayed(this, 250);
        }});
    }

    private void setSt(final St s) {
        if (Looper.myLooper() != Looper.getMainLooper()) { h.post(new Runnable() { public void run() { setSt(s); } }); return; }
        st = s;
        render();
    }

    private String emotion = "neutral";

    private void setEmotion(String e) {
        if (e == null) return;
        for (String x : EMOTIONS) if (x.equals(e)) { emotion = e; render(); return; }
    }

    private void render() {
        if (mic != null) { mic.bringToFront(); mic.invalidate(); }
    }

    // ───────────────────────── tocar el botón ─────────────────────────

    private int px(int n) { return Math.round(n * dp); }

    private GradientDrawable surface(int fill, int edge) {
        GradientDrawable b = new GradientDrawable();
        b.setColor(Ix3Face.tint(fill));
        b.setCornerRadius(px(16));
        b.setStroke(Math.max(1, px(1)), Ix3Face.tint(edge));
        return b;
    }

    private void action(LinearLayout row, String label, boolean primary, Runnable run) {
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(16);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(px(52));
        t.setPadding(px(6), px(6), px(6), px(6));
        t.setBackground(surface(primary ? 0xff135abe : 0xff172947, 0xff375785));
        t.setFocusable(true);
        t.setOnFocusChangeListener((view, focus) -> view.setBackground(
            surface(primary ? 0xff135abe : 0xff172947, focus ? Color.WHITE : 0xff375785)));
        t.setOnClickListener(view -> run.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(px(4), px(5), px(4), px(5));
        row.addView(t, lp);

    }

    private LinearLayout row(LinearLayout box) {
        LinearLayout r = new LinearLayout(a);
        box.addView(r, -1, -2);
        return r;
    }

    private android.app.Dialog panel;

    /** Color de la esfera y del panel (Ajustes → Asistente de voz). «theme» = el acento del tema. */
    void setOrbColor(String key) {
        sp.edit().putString("orb_color", key).apply();
        Ix3Face.color = key;
        if (mic != null) mic.invalidate();
    }

    String orbColor() { return sp.getString("orb_color", "theme"); }

    private void assistantPanel() {
        if (st != St.IDLE) { tap(); return; }
        if (panel != null && panel.isShowing()) return;
        final android.app.Dialog d = new android.app.Dialog(a);
        panel = d;
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(7), px(2), px(7), px(2));
        box.setBackground(surface(0xf4061023, 0xff245797));
        scroll.addView(box);
        LinearLayout head = row(box);
        head.setGravity(Gravity.CENTER_VERTICAL);
        MicView face = new MicView(a);
        face.greeting = true;
        head.addView(face, px(62), px(62));
        TextView reply = new TextView(a);
        reply.setText("¿En qué puedo ayudarte?");
        reply.setTextColor(Color.WHITE);
        reply.setTextSize(17);
        reply.setPadding(px(8), px(3), px(4), px(3));
        if (android.os.Build.VERSION.SDK_INT >= 19) reply.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        head.addView(reply, new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout details = new LinearLayout(a);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        box.addView(details,-1,-2);
        boolean narrow = a.getResources().getDisplayMetrics().widthPixels < px(560);
        LinearLayout commands = narrow ? row(box) : new LinearLayout(a);
        if (!narrow) head.addView(commands, px(248), -2);
        action(commands, "Hablar", true, () -> { d.dismiss(); startOffline(); });
        action(commands, "Más", false, () -> {
            boolean open = details.getVisibility() != View.VISIBLE;
            details.setVisibility(open ? View.VISIBLE : View.GONE);
            ((TextView) commands.getChildAt(1)).setText(open ? "Menos" : "Más");
            if (!open) {
                android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.hideSoftInputFromWindow(box.getWindowToken(), 0);
            }
        });
        action(commands, "Cerrar", false, d::dismiss);
        EditText input = new EditText(a);
        input.setHint("Prueba «Busca cafeterías cerca»");
        input.setHintTextColor(Ix3Face.tint(0xffb3c6e3));
        input.setTextColor(Color.WHITE);
        input.setTextSize(17);
        input.setSingleLine(true);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.setBackground(surface(0xff101e37, 0xff416999));
        input.setPadding(px(14), 0, px(8), 0);
        Runnable send = () -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) { reply.setText("Escribe una pregunta o elige una opción"); return; }
            d.dismiss();
            String result = offlineCommand(text);
            if (!result.isEmpty()) sayThenHide(result, 5000);
        };
        LinearLayout entry = row(details);
        entry.addView(input, new LinearLayout.LayoutParams(0, px(52), 3));
        action(entry, "Enviar", true, send);
        input.setOnEditorActionListener((v, id, event) -> {
            if (id != android.view.inputmethod.EditorInfo.IME_ACTION_SEND) return false;
            send.run();
            return true;
        });
        LinearLayout quick = row(details);
        action(quick, "Navegar", false, () -> { d.dismiss(); car.openNav(); });
        action(quick, "Tiempo", false, () -> reply.setText(offlineCommand("qué tiempo hace")));
        action(quick, "¿Qué suena?", false, () -> reply.setText(offlineCommand("qué suena")));
        LinearLayout buttons = row(details);
        commands.getChildAt(0).setContentDescription("Hablar con Voz Android");
        if (onlineOn() && VozAudio.supported()) {
            action(buttons, "En línea", false, () -> {
                if (!online()) { reply.setText("Sin conexión. Prueba Voz Android."); return; }
                d.dismiss();
                tap();
            });
        }
        action(buttons, "Ajustes de voz", false, () -> { d.dismiss(); car.openSettings(); });

        LinearLayout gallery = new LinearLayout(a);
        gallery.setOrientation(LinearLayout.VERTICAL);
        gallery.setVisibility(View.GONE);
        details.addView(gallery,-1,-2);
        LinearLayout stage = row(gallery);
        stage.setGravity(Gravity.CENTER_VERTICAL);
        MicView sample = new MicView(a);
        stage.addView(sample, px(112), px(112));
        TextView caption = new TextView(a);
        caption.setTextSize(19);
        caption.setTextColor(Color.WHITE);
        caption.setGravity(Gravity.CENTER);
        stage.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout controls = row(gallery);
        class Gestures implements Runnable {
            int index;
            boolean playing;
            void show(int n) {
                index=(n+Ix3Face.names.length)%Ix3Face.names.length;
                sample.preview=index;
                sample.invalidate();
                caption.setText((index+1)+" / "+Ix3Face.names.length+"   "+Ix3Face.names[index]);
            }
            void play(boolean on) {
                h.removeCallbacks(this);
                playing=on;
                ((TextView)controls.getChildAt(1)).setText(on ? "Pausa" : "Reproducir");
                if (on) h.postDelayed(this, 1900);
            }
            public void run() {
                if (!d.isShowing() || !gallery.isShown()) { play(false); return; }
                show(index+1);
                play(true);
            }
        }
        Gestures gestures = new Gestures();
        action(controls,"Anterior",false,() -> { gestures.play(false); gestures.show(gestures.index-1); });
        action(controls,"Reproducir",true,() -> gestures.play(!gestures.playing));
        action(controls,"Siguiente",false,() -> { gestures.play(false); gestures.show(gestures.index+1); });
        action(buttons,"47 gestos",false,() -> {
            boolean open = gallery.getVisibility() != View.VISIBLE;
            gallery.setVisibility(open ? View.VISIBLE : View.GONE);
            entry.setVisibility(open ? View.GONE : View.VISIBLE);
            quick.setVisibility(open ? View.GONE : View.VISIBLE);
            gestures.play(false);
            gestures.show(gestures.index);
            ((TextView)buttons.getChildAt(buttons.getChildCount()-1)).setText(open ? "Volver" : "47 gestos");
        });
        d.setContentView(scroll);
        android.view.Window win = d.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        win.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        d.setCanceledOnTouchOutside(false);
        Runnable hide = () -> {
            if (details.getVisibility() == View.GONE && d.isShowing()) d.dismiss();
        };
        d.setOnDismissListener(dialog -> {
            h.removeCallbacks(hide);
            h.removeCallbacks(gestures);
            if (panel == d) panel = null;
            if (mic != null && enabled()) mic.setVisibility(View.VISIBLE);
        });
        d.show();
        if (mic != null) mic.setVisibility(View.INVISIBLE);
        win.setLayout(Math.min(px(544), (int)(a.getResources().getDisplayMetrics().widthPixels * .96f)), -2);
        android.view.accessibility.AccessibilityManager accessibility =
            (android.view.accessibility.AccessibilityManager)a.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (accessibility == null || !accessibility.isEnabled()) h.postDelayed(hide, 15000);
    }

    private String personalCommand(String s) {
        if (s.matches("(hola|ayuda|que puedes hacer|hola garage|hola bmw)"))
            return "Pregunta por el tiempo, di «busca cafeterías cerca» o «qué suena».";
        if (s.matches(".*\\b(ventanillas?|ventanas?|calefaccion|climatizador|aire acondicionado|asientos?|temperatura interior|techo solar|luces del coche)\\b.*")
                || s.matches(".*\\b(sube|baja|pon|ajusta|cambia)\\b.*\\b(temperatura|grados|aire|luces|retrovisores)\\b.*"))
            return "iGARAGE no tiene acceso a ese control del vehículo.";
        if (s.matches(".*\\b(que tiempo hace|clima|tiempo de hoy|que temperatura hace|temperatura exterior|como esta el tiempo)\\b.*")) {
            String weather = car.weather();
            return weather == null ? "Todavía no hay datos meteorológicos." : weather;
        }
        if (s.matches("(abre |inicia )?(el )?(mapa|navegacion|navegador)")) {
            car.openNav();
            return "";
        }
        if (s.matches("(pon |activa |cambia a |cambia al )?(el )?modo (oscuro|claro)")) {
            car.setColorMode(s.endsWith("oscuro") ? "dark" : "light");
            return "Modo " + (s.endsWith("oscuro") ? "oscuro" : "claro");
        }
        java.util.regex.Matcher places = java.util.regex.Pattern.compile(
            "^(?:busca|buscar|encuentra|hay) (.+?) (cerca de mi destino|cerca del destino|cerca de mi|cerca|por aqui)$").matcher(s);
        if (places.matches()) {
            boolean dest = places.group(2).endsWith("destino");
            sayThenHide("Buscando " + places.group(1) + "…", 6500);
            car.searchPlaces(places.group(1), dest ? "destination" : "here", 0, result -> {
                if (result.startsWith("true")) say("");
                else sayThenHide(result.contains("no GPS") ? "Falta una posición GPS."
                    : result.contains("no active route") ? "Primero inicia una ruta."
                    : result.contains("nothing found") ? "No hay resultados cerca."
                    : "No se pudo completar la búsqueda.", 4500);
            });
            return "";
        }
        if (s.matches("(sube|baja|cambia|para|deten) .*") &&
                !s.matches(".*\\b(volumen|musica|cancion|pista|audio|reproduccion|ruta|navegacion)\\b.*"))
            return "¿Quieres ajustar el volumen o controlar la música?";
        if (s.matches("(cancela|deten|termina|para) (la )?(ruta|navegacion)")) {
            if (Nav.active == null) return "No hay una ruta activa.";
            car.stopNav();
            return "Fin de la navegación.";
        }
        return null;
    }


    private void tap() {
        switch (st) {
            case IDLE:
                start();
                break;
            case SPEAKING:   // interrumpir y volver a escuchar
                xz.abort();
                audio.flush();
                listen();
                break;
            case OFFLINE:
                stopOffline();
                break;
            default:
                end("");
        }
    }

    private void start() {
        // Modern: antes de Android 6 el permiso viene con la instalación (checkSelfPermission no existe ahí)
        if (!Modern.hasPermissions(a, android.Manifest.permission.RECORD_AUDIO)) {
            Modern.requestPermissions(a, REQ_MIC, android.Manifest.permission.RECORD_AUDIO);
            return;
        }
        if (!online() || !VozAudio.supported() || !sp.getBoolean("online", true)) { startOffline(); return; }
        if (!xz.activated()) { activate(true); return; }
        // como el firmware al encender: consulta OTA para refrescar la dirección y el token del WebSocket
        setSt(St.CONNECTING);
        say("Habla, te escucho…");
        startPreroll();
        new Thread(new Runnable() { public void run() {
            try {
                Xiaozhi.Ota o = xz.checkOta();
                if (o.needsActivation()) {
                    h.post(new Runnable() { public void run() { setSt(St.IDLE); xz.forget(); activate(true); } });
                    return;
                }
            } catch (Throwable e) { log("OTA antes de conectar: " + e); }
            h.post(new Runnable() { public void run() { if (st == St.CONNECTING) connect(); } });
        }}, "voz-ota").start();
    }

    private boolean pendingAndroidVoice;

    void onPermission(boolean ok) {
        boolean androidVoice = pendingAndroidVoice;
        pendingAndroidVoice = false;
        if (ok) h.post(() -> { if (androidVoice) startOffline(); else start(); });
        else sayThenHide("Sin permiso de micrófono el asistente no puede oírte", 4000);
    }

    private boolean online() {
        try {
            NetworkInfo ni = ((ConnectivityManager) a.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable e) { return true; }
    }

    // ───────────────────────── Xiaozhi ─────────────────────────

    /** ¿Sonaba música antes de que hablara el asistente? (su propia voz también cuenta como «música» en Android) */
    private boolean musicBefore;

    private void connect() {
        try { if (!audio.micRunning()) musicBefore = ((AudioManager) a.getSystemService(Context.AUDIO_SERVICE)).isMusicActive(); } catch (Throwable ignored) { Guard.soft(ignored); }
        setSt(St.CONNECTING);
        focus(true);
        xz.open(new Xiaozhi.Events() {
            public void onReady() {
                h.post(new Runnable() { public void run() {
                    audio.startPlayer(xz.serverRate);
                    listen();
                }});
            }
            public void onStt(final String text) {
                lastHeard = lastAnswer = System.currentTimeMillis();
                h.post(new Runnable() { public void run() { say("🗣 " + text); setSt(St.THINKING); } });
            }
            public void onTts(final String state, final String text) {
                h.post(new Runnable() { public void run() { tts(state, text); } });
            }
            public void onEmotion(final String e) { h.post(new Runnable() { public void run() { setEmotion(e); } }); }
            public void onMcp(JSONObject p) { mcp(p); }
            public void onAudio(byte[] opus) { if (st == St.SPEAKING || st == St.THINKING) audio.play(opus); }
            public void onClosed(final String why) {
                h.post(new Runnable() { public void run() {
                    boolean wasConnecting = st == St.CONNECTING;
                    end("");
                    log("cerrado: " + why);
                    if (wasConnecting) {   // no hubo conexión: modo básico
                        sayThenHide("Xiaozhi no responde. Uso el modo básico.", 3000);
                        h.postDelayed(new Runnable() { public void run() { startOffline(); } }, 1200);
                    }
                }});
            }
        });
    }

    // ── micrófono adelantado: graba desde el toque, mientras se conecta, para no perder el comienzo de la frase ──
    private final java.util.ArrayDeque<byte[]> pre = new java.util.ArrayDeque<>();
    private volatile boolean live;

    private final VozAudio.Packet micCb = new VozAudio.Packet() {
        public void on(byte[] opus) {
            if (live) { xz.audio(opus); return; }
            synchronized (pre) { if (pre.size() < 400) pre.add(opus); }   // hasta 8 s mientras conecta
        }
        public void level(int p) { vad(p); }
    };

    private void startPreroll() {
        try { musicBefore = ((AudioManager) a.getSystemService(Context.AUDIO_SERVICE)).isMusicActive(); } catch (Throwable ignored) { Guard.soft(ignored); }
        live = false;
        synchronized (pre) { pre.clear(); }
        resetVad();
        audio.startMic(micCb);
    }

    private void listen() {
        emotion = "neutral";
        boolean pre0 = st == St.CONNECTING && audio.micRunning();
        setSt(St.LISTENING);
        say("Te escucho…");
        lastHeard = System.currentTimeMillis();
        xz.listen(true);
        if (pre0) {   // lo que dijo mientras conectaba va primero, en orden
            synchronized (pre) {
                for (byte[] b : pre) xz.audio(b);
                pre.clear();
                live = true;
            }
        } else {
            resetVad();
            live = true;
            audio.startMic(micCb);
        }
        h.removeCallbacks(idleCheck);
        h.postDelayed(idleCheck, 1000);
    }

    /**
     * Detector de voz propio (modo «manual» del protocolo): umbral que se adapta al ruido del carro, y cuando hubo
     * al menos 0,16 s de voz (frases cortas como «pausa») y luego 0,8 s de silencio, le dice al servidor que terminó.
     * Una frase de más de 12 s se corta igual.
     */
    private volatile int speechMs, quietMs, phraseMs;
    private volatile float noise = 300;

    private void resetVad() { speechMs = 0; quietMs = 0; phraseMs = 0; }

    private void vad(int peak) {   // hilo del micrófono, cada 20 ms
        if (st != St.LISTENING && st != St.CONNECTING) return;
        float thr = Math.max(700, Math.min(2500, noise * 2.5f));
        if (peak > thr) { speechMs += 20; quietMs = 0; lastHeard = System.currentTimeMillis(); }
        else {
            quietMs += 20;
            noise = noise * 0.97f + Math.max(50, peak) * 0.03f;   // piso de ruido, solo con silencio
        }
        if (speechMs > 0) phraseMs += 20;
        if (st != St.LISTENING) return;   // mientras conecta solo se cuenta
        if ((speechMs >= 160 && quietMs >= 800) || phraseMs >= 12000) {
            resetVad();
            h.post(new Runnable() { public void run() { endOfSpeech(); } });
        }
    }

    private void endOfSpeech() {
        if (st != St.LISTENING) return;
        audio.stopMic();
        xz.listen(false);
        setSt(St.THINKING);
        say("Pensando…");
        final long at = System.currentTimeMillis();
        lastAnswer = 0;
        h.postDelayed(new Runnable() { public void run() {
            if (st == St.THINKING && lastAnswer < at) { log("sin respuesta del servidor en 25 s"); end("Xiaozhi no respondió. Intenta de nuevo."); }
        }}, 25000);
    }

    private volatile long lastAnswer;

    /** Si nadie habla en 12 s, se cierra la conversación. */
    private final Runnable idleCheck = new Runnable() { public void run() {
        if (st != St.LISTENING) return;
        if (System.currentTimeMillis() - lastHeard > 12000) { end("Hasta luego"); return; }
        h.postDelayed(this, 1000);
    }};

    private void tts(String state, String text) {
        lastAnswer = System.currentTimeMillis();
        if ("start".equals(state)) {
            audio.stopMic();   // sin cancelador de eco: el micrófono descansa mientras habla
            setSt(St.SPEAKING);
        } else if ("sentence_start".equals(state) && text != null && !text.trim().startsWith("%")) {   // «% herramienta…» es interno
            say(text);
        } else if ("stop".equals(state)) {
            if (st == St.SPEAKING) h.postDelayed(new Runnable() { public void run() { if (st == St.SPEAKING) listen(); } }, 600);
        } else if ("alert".equals(state) && text != null) {
            say(text);
        }
    }

    private void end(String msg) {
        h.removeCallbacks(idleCheck);
        audio.stopMic();
        live = false;
        synchronized (pre) { pre.clear(); }
        audio.stopPlayer();
        xz.close();
        focus(false);
        setSt(St.IDLE);
        if (msg == null || msg.isEmpty()) say(null); else sayThenHide(msg, 2000);
    }

    void stop() {
        if (panel != null) panel.dismiss();
        end("");
        stopOffline();
        if (tts != null) try { tts.shutdown(); } catch (Throwable ignored) { Guard.soft(ignored); }
        tts = null;
    }

    private void focus(boolean on) {
        try {
            AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
            if (on) am.requestAudioFocus(focusL, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            else am.abandonAudioFocus(focusL);
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    // ───────────────────────── activación ─────────────────────────

    private void activate(final boolean thenTalk) {
        if (activating) return;
        activating = true;
        setSt(St.ACTIVATING);
        say("Buscando a Xiaozhi…");
        new Thread(new Runnable() { public void run() {
            try {
                final Xiaozhi.Ota o = xz.checkOta();
                if (!o.needsActivation()) {
                    h.post(new Runnable() { public void run() {
                        activating = false;
                        setSt(St.IDLE);
                        sayThenHide("Asistente listo", 2000);
                        if (thenTalk) connect();
                    }});
                    return;
                }
                h.post(new Runnable() { public void run() { showCode(o.code, o.message); } });
                long until = System.currentTimeMillis() + 5 * 60 * 1000;
                while (activating && System.currentTimeMillis() < until) {
                    int r = o.challenge != null ? xz.activate() : 202;
                    if (r == 200 || o.challenge == null) {
                        Thread.sleep(r == 200 ? 500 : 5000);
                        Xiaozhi.Ota again = xz.checkOta();
                        if (!again.needsActivation()) {
                            h.post(new Runnable() { public void run() {
                                activating = false;
                                if (actDlg != null) actDlg.dismiss();
                                setSt(St.IDLE);
                                sayThenHide("¡Listo! iGARAGE quedó vinculado a tu cuenta de Xiaozhi.", 4000);
                            }});
                            return;
                        }
                        if (again.code != null && !again.code.equals(o.code)) {
                            final Xiaozhi.Ota n = again;
                            o.code = n.code; o.challenge = n.challenge;
                            h.post(new Runnable() { public void run() { showCode(n.code, n.message); } });
                        }
                    } else Thread.sleep(r == 202 ? 3000 : 8000);
                }
                h.post(new Runnable() { public void run() {
                    if (actDlg != null) actDlg.dismiss();
                    if (activating) sayThenHide("Se acabó el tiempo. Toca el micrófono para pedir otro código.", 5000);
                    activating = false;
                    setSt(St.IDLE);
                }});
            } catch (final Throwable e) {
                log("activación: " + e);
                h.post(new Runnable() { public void run() {
                    activating = false;
                    if (actDlg != null) actDlg.dismiss();
                    setSt(St.IDLE);
                    sayThenHide("No pude hablar con Xiaozhi (" + e.getMessage() + "). Uso el modo básico.", 5000);
                    if (thenTalk) h.postDelayed(new Runnable() { public void run() { startOffline(); } }, 1500);
                }});
            }
        }}, "voz-act").start();
    }

    private void showCode(String code, String msg) {
        say(null);
        if (actDlg != null) actDlg.dismiss();
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = (int) (24 * dp);
        box.setPadding(p, p, p, p);
        TextView t1 = new TextView(a);
        t1.setText("Entra a xiaozhi.me → Consola → Agregar dispositivo, y escribe este código:");
        t1.setTextSize(17);
        t1.setGravity(Gravity.CENTER);
        box.addView(t1);
        TextView c = new TextView(a);
        c.setText(code == null ? "…" : code.replaceAll("(\\d{3})(\\d{3})", "$1 $2"));
        c.setTextSize(54);
        c.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        c.setTextColor(0xFF3DDCC4);
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, (int) (16 * dp), 0, (int) (16 * dp));
        box.addView(c);
        TextView t2 = new TextView(a);
        t2.setText("Esta ventana se cierra sola cuando quede vinculado.");
        t2.setTextSize(14);
        t2.setGravity(Gravity.CENTER);
        box.addView(t2);
        actDlg = new AlertDialog.Builder(a).setTitle("Vincular el asistente de voz").setView(box)
            .setNegativeButton("Cancelar", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { activating = false; }
            }).setCancelable(false).create();
        actDlg.show();
    }

    // ───────────────────────── ajustes (mantener presionado el botón) ─────────────────────────

    void settings() {
        final String[] items = {
            xz.activated() ? "Vinculado a Xiaozhi ✓ (volver a vincular)" : "Vincular con Xiaozhi",
            sp.getBoolean("online", true) ? "Usar Xiaozhi con internet: sí" : "Usar Xiaozhi con internet: no (solo modo básico)",
            "Servidor propio (dirección OTA)…",
            "Probar el modo básico (sin internet)",
            "Ocultar el botón del micrófono"
        };
        new AlertDialog.Builder(a).setTitle("Asistente de voz").setItems(items, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                if (w == 0) { xz.forget(); activate(false); }
                else if (w == 1) sp.edit().putBoolean("online", !sp.getBoolean("online", true)).apply();
                else if (w == 2) otaDialog();
                else if (w == 3) startOffline();
                else if (w == 4) {
                    sp.edit().putBoolean("on", false).apply();
                    if (mic != null) mic.setVisibility(View.GONE);
                    android.widget.Toast.makeText(a, "Para volver a verlo: Ajustes → Asistente de voz", android.widget.Toast.LENGTH_LONG).show();
                }
            }
        }).setNegativeButton("Cerrar", null).show();
    }

    void otaDialog() { otaDialog(null); }

    void otaDialog(final Runnable after) {
        final EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        e.setText(sp.getString("ota_url", ""));
        e.setHint(Xiaozhi.OTA_DEFAULT);
        new AlertDialog.Builder(a).setTitle("Dirección OTA del servidor")
            .setMessage("Déjalo vacío para usar el servidor público xiaozhi.me.").setView(e)
            .setPositiveButton("Guardar", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    sp.edit().putString("ota_url", e.getText().toString().trim()).apply();
                    xz.forget();
                    if (after != null) after.run();
                }
            }).setNegativeButton("Cancelar", null).show();
    }

    boolean onlineOn() { return sp.getBoolean("online", true); }
    void setOnline(boolean on) { sp.edit().putBoolean("online", on).apply(); }
    boolean activatedNow() { return xz.activated(); }
    void relink() { xz.forget(); activate(false); }
    void testOffline() { startOffline(); }
    String otaLabel() { String u = sp.getString("ota_url", ""); return u.isEmpty() ? "xiaozhi.me" : u.replaceFirst("^https?://", ""); }

    void setEnabled(boolean on) {
        sp.edit().putBoolean("on", on).apply();
        if (!on) { end(""); stopOffline(); }
        if (mic != null) mic.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    // ───────────────────────── herramientas MCP (lo que Xiaozhi puede hacer en el carro) ─────────────────────────

    private void mcp(JSONObject p) {
        try {
            String method = p.optString("method");
            if (!p.has("id")) return;   // notificación: no se responde
            Object id = p.get("id");
            JSONObject r = new JSONObject().put("jsonrpc", "2.0").put("id", id);
            JSONObject params = p.optJSONObject("params");
            if ("initialize".equals(method)) {
                String ver = params != null ? params.optString("protocolVersion", "2024-11-05") : "2024-11-05";
                r.put("result", new JSONObject().put("protocolVersion", ver)
                    .put("capabilities", new JSONObject().put("tools", new JSONObject()))
                    .put("serverInfo", new JSONObject().put("name", "garage-os").put("version", "1")));
            } else if ("tools/list".equals(method)) {
                r.put("result", new JSONObject().put("tools", tools()));
            } else if ("tools/call".equals(method) && params != null
                    && ASYNC.contains(params.optString("name"))) {
                navigateAsync(r, params.optString("name"), params.optJSONObject("arguments"));
                return;   // la respuesta sale cuando la ruta está calculada (o falla)
            } else if ("tools/call".equals(method) && params != null) {
                String out = call(params.optString("name"), params.optJSONObject("arguments"));
                boolean err = out.startsWith("error:");
                r.put("result", new JSONObject().put("isError", err)
                    .put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", out))));
            } else {
                r.put("error", new JSONObject().put("code", -32601).put("message", "Method not found: " + method));
            }
            xz.mcpReply(r);
        } catch (Throwable e) {
            log("mcp: " + e);
        }
    }

    private static JSONObject tool(String name, String desc, JSONObject props, String... required) throws Exception {
        JSONObject schema = new JSONObject().put("type", "object").put("properties", props == null ? new JSONObject() : props);
        if (required.length > 0) { JSONArray rq = new JSONArray(); for (String s : required) rq.put(s); schema.put("required", rq); }
        return new JSONObject().put("name", name).put("description", desc).put("inputSchema", schema);
    }

    private JSONArray tools() throws Exception {
        JSONArray t = new JSONArray();
        t.put(tool("self.get_device_status",
            "iGARAGE car screen status: speaker volume (0-100), what music is playing, network. Use before changing volume relatively.", null));
        t.put(tool("self.audio_speaker.set_volume", "Set the car screen media volume, 0-100.",
            new JSONObject().put("volume", new JSONObject().put("type", "integer").put("minimum", 0).put("maximum", 100)), "volume"));
        t.put(tool("self.music.control",
            "Control the music playing in the car: play, pause, next (next song), previous (previous song).",
            new JSONObject().put("action", new JSONObject().put("type", "string")
                .put("enum", new JSONArray().put("play").put("pause").put("next").put("previous"))), "action"));
        t.put(tool("self.music.open", "Open the music app on the car screen.", null));
        t.put(tool("self.navigation.navigate_to",
            "Start turn-by-turn navigation to a destination (address, place name or business). The route and directions are shown on iGARAGE's own map; no other app is opened.",
            new JSONObject().put("destination", new JSONObject().put("type", "string")), "destination"));
        t.put(tool("self.navigation.search_places",
            "Find places of a kind (gas station, parking, cafe, restaurant, pharmacy, ATM, charging station, car wash...) or with a name "
            + "near the car, near the route's destination, or near a result of the previous search. Results come nearest first, numbered, "
            + "and are also shown on the screen. Read the names to the user, then call self.navigation.choose_place.",
            new JSONObject().put("query", new JSONObject().put("type", "string").put("description", "kind of place or name, in the user's words"))
                .put("near", new JSONObject().put("type", "string").put("enum", new JSONArray().put("here").put("destination").put("result"))
                    .put("description", "here = around the car (default); destination = around the active route's destination; result = around result 'number' of the previous search"))
                .put("number", new JSONObject().put("type", "integer").put("minimum", 1).put("description", "only with near=result")),
            "query"));
        t.put(tool("self.navigation.choose_place",
            "Go to one of the results of the last self.navigation.search_places, by its number (1 = first/nearest). "
            + "mode=stop adds it as a stop on the current route (e.g. 'add it as a stop', 'on the way'); mode=go makes it the new destination. "
            + "If the user names a result, use its number.",
            new JSONObject().put("number", new JSONObject().put("type", "integer").put("minimum", 1))
                .put("mode", new JSONObject().put("type", "string").put("enum", new JSONArray().put("go").put("stop"))),
            "number"));
        t.put(tool("self.navigation.open", "Open the map / navigation app on the car screen.", null));
        t.put(tool("self.navigation.stop", "Stop the current turn-by-turn navigation.", null));
        t.put(tool("self.music.play_search",
            "Search and play music in the car's music app: a song, artist, album, genre or playlist (e.g. 'Shakira', 'rock en español').",
            new JSONObject().put("query", new JSONObject().put("type", "string")), "query"));
        t.put(tool("self.video.open",
            "Show videos: with a query, search videos on YouTube; without query, open the home screen's video picker.",
            new JSONObject().put("query", new JSONObject().put("type", "string"))));
        t.put(tool("self.app.open", "Open any installed Android app on the car screen by its name (e.g. 'Spotify', 'Waze', 'YouTube', 'Chrome', 'Ajustes').",
            new JSONObject().put("name", new JSONObject().put("type", "string")), "name"));
        t.put(tool("self.app.list", "List the names of the apps installed on the car screen.", null));
        t.put(tool("self.home.go", "Go back to the iGARAGE home screen (close settings, menus and other apps).", null));
        t.put(tool("self.theme.set_home",
            "Change the iGARAGE home screen design. Options: aurora, cobalto, faro, carbono, cards (Premium Cards), cockpit (Sport Cockpit), mirage (Mirage Glass), panorama, custom (el tema propio hecho en iGarage Studio), or none (classic).",
            new JSONObject().put("theme", new JSONObject().put("type", "string").put("enum", new JSONArray()
                .put("aurora").put("cobalto").put("faro").put("carbono").put("cards").put("cockpit").put("mirage").put("panorama").put("custom").put("none"))), "theme"));
        // 1.12.13: temas y cuadros
        JSONObject str = new JSONObject().put("type", "string");
        t.put(tool("self.theme.list", "Lista los temas (diseños del inicio) que hay en iGARAGE, cuál está puesto y el nombre del tema propio hecho en iGarage Studio.", null));
        t.put(tool("self.theme.set_accent",
            "Cambia el color de acento de iGARAGE (ruta del mapa, barras, botones). Acepta un código #RRGGBB, el nombre de un color de pintura de carro (por ejemplo «Miami Blue», «Nardo Grey», «Rosso Corsa») o su código de pintura (por ejemplo «P5W»).",
            new JSONObject().put("color", str), "color"));
        t.put(tool("self.box.list", "Lista los cuadros del tema propio en la pantalla de ahora: sus funciones, posición en la rejilla (12 columnas × 8 filas en horizontal, 8 × 12 en vertical) y los gestos que tienen.", null));
        t.put(tool("self.box.show",
            "Cambia la función que se ve en un cuadro del inicio. box: una función que ya está en ese cuadro (music, map, clock, weather, vehicle, youtube); function: la que se quiere ver (music, clock, weather, vehicle o youtube).",
            new JSONObject().put("box", str).put("function", str), "box", "function"));
        t.put(tool("self.box.move",
            "Mueve o cambia el tamaño de un cuadro del tema propio. box: una función del cuadro. x, y: columna y fila de arriba a la izquierda (desde 0); w, h: ancho y alto en celdas. Rejilla de 12×8 en horizontal (8×12 en vertical). Los cuadros no se pueden encimar.",
            new JSONObject().put("box", str).put("x", new JSONObject().put("type", "integer")).put("y", new JSONObject().put("type", "integer"))
                .put("w", new JSONObject().put("type", "integer")).put("h", new JSONObject().put("type", "integer")), "box"));
        t.put(tool("self.box.set_gesture",
            "Asigna qué hace un gesto en un cuadro del tema propio. gesture: tap, doubleTap, longPress, swipeLeft, swipeRight, swipeUp o swipeDown. action: none, default, next, prev, voice (el asistente), show:FUNCIÓN (por ejemplo show:youtube), app:PAQUETE (abrir una app instalada) o fn:FUNCIÓN de iGARAGE (settings, apps, nav, music, radio, bt, cam, files, web, phone, obd, aa, carplay, nav_home, nav_work).",
            new JSONObject().put("box", str).put("gesture", new JSONObject().put("type", "string").put("enum", new JSONArray()
                .put("tap").put("doubleTap").put("longPress").put("swipeLeft").put("swipeRight").put("swipeUp").put("swipeDown"))).put("action", str),
            "box", "gesture", "action"));
        t.put(tool("self.theme.set_color_mode", "Switch iGARAGE between dark mode, light mode, follow the system, or automatic (day/night).",
            new JSONObject().put("mode", new JSONObject().put("type", "string").put("enum", new JSONArray().put("dark").put("light").put("system").put("auto"))), "mode"));
        t.put(tool("self.screen.set_brightness", "Set the car screen brightness, 0-100.",
            new JSONObject().put("brightness", new JSONObject().put("type", "integer").put("minimum", 0).put("maximum", 100)), "brightness"));
        t.put(tool("self.weather.get", "Current weather shown on the car screen (temperature, city, conditions, humidity, wind).", null));
        t.put(tool("self.settings.open",
            "Open a iGARAGE settings section: vehicle, maintenance, home, dock, appearance, personalization, map, music, assistant, connection, system, about.",
            new JSONObject().put("section", new JSONObject().put("type", "string")), "section"));
        return t;
    }

    /**
     * navigate_to responde cuando la ruta ya está en el mapa (o con el motivo del fallo), para que el asistente no
     * diga «ya tienes la ruta» antes de tiempo. Corre aparte: el hilo del WebSocket sigue recibiendo mientras tanto.
     */
    /** Herramientas que responden cuando terminan (búsqueda o ruta por la red), no en el momento. */
    static final java.util.Set<String> ASYNC = new java.util.HashSet<String>(java.util.Arrays.asList(
        "self.navigation.navigate_to", "self.navigation.search_places", "self.navigation.choose_place"));

    private void navigateAsync(final JSONObject r, final String name, JSONObject args) {
        final JSONObject a = args == null ? new JSONObject() : args;
        final String d = "self.navigation.navigate_to".equals(name) ? a.optString("destination").trim() : a.toString();
        final java.util.concurrent.atomic.AtomicBoolean sent = new java.util.concurrent.atomic.AtomicBoolean();
        final Done reply = new Done() { public void done(final String out) {
            if (!sent.compareAndSet(false, true)) return;
            log("herramienta " + name + " " + d + " → " + out);
            new Thread(new Runnable() { public void run() {   // el envío va por la red: fuera del hilo principal
                try {
                    r.put("result", new JSONObject().put("isError", out.startsWith("error:"))
                        .put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", out))));
                    xz.mcpReply(r);
                } catch (Throwable e) { log("mcp: " + e); }
            }}, "voz-nav").start();
        }};
        if (d.isEmpty()) { reply.done("error: empty destination"); return; }
        h.post(new Runnable() { public void run() {
            try {
                if ("self.navigation.search_places".equals(name))
                    car.searchPlaces(a.optString("query"), a.optString("near", "here"), a.optInt("number", 0), reply);
                else if ("self.navigation.choose_place".equals(name))
                    car.choosePlace(a.optInt("number", 0), a.optString("mode", "go"), reply);
                else car.navigateTo(d, reply);
            }
            catch (Throwable e) { reply.done("error: " + e.getMessage()); }
        }});
        h.postDelayed(new Runnable() { public void run() {
            reply.done("self.navigation.search_places".equals(name) ? "error: the search is taking too long"
                : "error: the route is taking too long to calculate; it may still appear on the map");
        }}, 25000);
    }

    private String call(final String name, final JSONObject args) {
        final String[] res = {"error: unknown tool " + name};
        final Object lock = new Object();
        final boolean[] done = {false};
        h.post(new Runnable() { public void run() {
            try { res[0] = call0(name, args == null ? new JSONObject() : args); }
            catch (Throwable e) { res[0] = "error: " + e.getMessage(); }
            synchronized (lock) { done[0] = true; lock.notifyAll(); }
        }});
        synchronized (lock) {
            long until = System.currentTimeMillis() + 4000;
            while (!done[0] && System.currentTimeMillis() < until) {
                try { lock.wait(200); } catch (InterruptedException ignored) { }
            }
        }
        log("herramienta " + name + " " + args + " → " + res[0]);
        return res[0];
    }

    private String call0(String name, JSONObject args) throws Exception {
        AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if ("self.get_device_status".equals(name)) {
            int vol = Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / Math.max(1, max));
            String np = car.nowPlaying();
            return new JSONObject().put("audio_speaker", new JSONObject().put("volume", vol))
                .put("music", new JSONObject().put("playing", musicBefore).put("track", np == null ? "" : np))
                .put("network", online() ? "online" : "offline").toString();
        }
        if ("self.audio_speaker.set_volume".equals(name)) {
            int v = Math.max(0, Math.min(100, args.optInt("volume", 50)));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max / 100f), 0);
            return "true";
        }
        if ("self.music.control".equals(name)) {
            String act = args.optString("action");
            int k = "next".equals(act) ? android.view.KeyEvent.KEYCODE_MEDIA_NEXT
                : "previous".equals(act) ? android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
                : "pause".equals(act) ? (musicBefore ? android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : 0)
                : (musicBefore ? 0 : android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            if (k != 0 && ("pause".equals(act) || "play".equals(act))) musicBefore = !musicBefore;
            pendingMedia = k;   // se aplica al terminar de hablar, para no pelear con el audio de la respuesta
            return "true";
        }
        if ("self.music.open".equals(name)) { car.openMusic(); return "true"; }
        if ("self.navigation.navigate_to".equals(name)) {
            String d = args.optString("destination").trim();
            if (d.isEmpty()) return "error: empty destination";
            car.navigateTo(d, null);
            return "true";
        }
        if ("self.navigation.open".equals(name)) { car.openNav(); return "true"; }
        if ("self.navigation.stop".equals(name)) { car.stopNav(); return "true"; }
        if ("self.music.play_search".equals(name)) {
            pendingSearch = args.optString("query").trim();   // al terminar de hablar, para no pelear con la respuesta
            return pendingSearch.isEmpty() ? "error: empty query" : "true";
        }
        if ("self.video.open".equals(name)) return car.videos(args.optString("query").trim()) ? "true" : "error: no video app";
        if ("self.app.open".equals(name)) {
            String opened = car.openApp(args.optString("name"));
            return opened != null ? "opened " + opened : "error: app not found. Installed: " + car.listApps();
        }
        if ("self.app.list".equals(name)) return car.listApps();
        if ("self.home.go".equals(name)) { car.goHome(); return "true"; }
        if ("self.theme.set_home".equals(name)) return car.setHomeTheme(args.optString("theme")) ? "true" : "error: unknown theme";
        if ("self.theme.set_color_mode".equals(name)) { car.setColorMode(args.optString("mode", "dark")); return "true"; }
        if ("self.screen.set_brightness".equals(name)) { car.setBrightness(Math.max(0, Math.min(100, args.optInt("brightness", 70)))); return "true"; }
        if ("self.weather.get".equals(name)) { String w = car.weather(); return w == null ? "error: no weather data yet" : w; }
        if ("self.settings.open".equals(name)) return car.openSettingsSection(args.optString("section")) ? "true" : "error: unknown section";
        if (name.startsWith("self.box.") || "self.theme.list".equals(name) || "self.theme.set_accent".equals(name)) return car.themeTool(name, args);
        return "error: unknown tool " + name;
    }

    /** Tecla multimedia pendiente: «siguiente canción» se aplica cuando el asistente se calla. */
    private int pendingMedia;
    private String pendingSearch;
    private final Runnable applyMedia = new Runnable() { public void run() {
        if (pendingMedia != 0) { car.media(pendingMedia); pendingMedia = 0; }
        if (pendingSearch != null) { String q = pendingSearch; pendingSearch = null; car.playMusic(q); }
    }};
    {
        // revisa cada segundo si ya terminó de hablar
        new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() {
            if ((pendingMedia != 0 || pendingSearch != null) && st != St.SPEAKING && st != St.THINKING) applyMedia.run();
            h.postDelayed(this, 700);
        }});
    }

    // ───────────────────────── modo básico (sin internet) ─────────────────────────

    private void startOffline() {
        if (!SpeechRecognizer.isRecognitionAvailable(a)) {
            sayThenHide("Este equipo no tiene reconocimiento de voz de Android.", 4000);
            return;
        }
        // Modern: antes de Android 6 el permiso viene con la instalación (checkSelfPermission no existe ahí)
        if (!Modern.hasPermissions(a, android.Manifest.permission.RECORD_AUDIO)) {
            pendingAndroidVoice = true;
            Modern.requestPermissions(a, REQ_MIC, android.Manifest.permission.RECORD_AUDIO);
            return;
        }
        initTts();
        stopOffline();
        setSt(St.OFFLINE);
        say("Te escucho…");
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(a);
            sr.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle b) { }
                public void onBeginningOfSpeech() { }
                public void onRmsChanged(float v) { }
                public void onBufferReceived(byte[] b) { }
                public void onEndOfSpeech() { }
                public void onError(int e) {
                    stopOffline();
                    sayThenHide(e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        ? "No te entendí" : "El reconocimiento de voz falló (" + e + ")", 2500);
                }
                public void onResults(Bundle b) {
                    ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    stopOffline();
                    String said = r != null && !r.isEmpty() ? r.get(0) : "";
                    String reply = offlineCommand(said);
                    if (reply.isEmpty()) {
                        if (bubble != null && bubble.getText().toString().startsWith("Buscando ")) return;
                        say("");
                        return;
                    }
                    sayThenHide("🗣 " + said + "\n" + reply, 4000);
                    speak(reply);
                }
                public void onPartialResults(Bundle b) {
                    ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (r != null && !r.isEmpty() && !r.get(0).isEmpty()) say("🗣 " + r.get(0));
                }
                public void onEvent(int t, Bundle b) { }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO");
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            sr.startListening(i);
        } catch (Throwable e) {
            log("modo básico: " + e);
            stopOffline();
            sayThenHide("No pude usar el reconocimiento de voz", 3000);
        }
    }

    private void stopOffline() {
        if (sr != null) {
            try { sr.cancel(); sr.destroy(); } catch (Throwable ignored) { Guard.soft(ignored); }
            sr = null;
        }
        if (st == St.OFFLINE) setSt(St.IDLE);
    }

    private void initTts() {
        if (tts != null) return;
        tts = new TextToSpeech(a, new TextToSpeech.OnInitListener() {
            public void onInit(int s) {
                if (s == TextToSpeech.SUCCESS && tts != null) {
                    int r = tts.setLanguage(new Locale("es", "CO"));
                    if (r < 0) tts.setLanguage(new Locale("es", "ES"));
                    ttsReady = true;
                }
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void speakOld(String s) { tts.speak(s, TextToSpeech.QUEUE_FLUSH, null); }

    private void speak(String s) {
        if (tts == null || !ttsReady || s == null || s.isEmpty()) return;
        // speak(…, Bundle, id) es de Android 5; en 4.x va la forma vieja (con HashMap)
        if (android.os.Build.VERSION.SDK_INT >= 21) tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "voz");
        else speakOld(s);
    }

    static String norm(String s) {
        String n = Normalizer.normalize(s == null ? "" : s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Comandos fijos del modo básico. Devuelve lo que se responde en voz alta. */
    String offlineCommand(String said) {
        {
            said = said.trim().replaceFirst("(?iu)^hola[, ]+(?:b *m *w|garage)[, ]+", "");
            String result = personalCommand(norm(said));
            if (result != null) return result;
        }
        String s = norm(said);
        AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(?:llevame|llevarme|navega|navegar|ir|vamos|como llego|ruta)(?: hasta| hacia| a la| al| a)? (.+)$").matcher(s);
        if (m.find() && !s.startsWith("ir a la siguiente")) {
            String dest = said.trim().replaceFirst("(?i)^\\S+(\\s+(hasta|hacia|a la|al|a))?\\s+", "");
            car.navigateTo(dest, null);
            return "Vamos a " + dest;
        }
        m = java.util.regex.Pattern.compile("volumen (?:al|a|en) (\\d{1,3})").matcher(s);
        if (m.find()) {
            int v = Math.max(0, Math.min(100, Integer.parseInt(m.group(1))));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max / 100f), 0);
            return "Volumen al " + v;
        }
        if (s.matches(".*\\b(sube|subir|mas)\\b.*\\b(volumen|duro|alto)\\b.*") || s.matches(".*\\bsube\\b.*")) {
            for (int i = 0; i < 2; i++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0);
            return "Listo";
        }
        if (s.matches(".*\\b(baja|bajar|menos)\\b.*\\b(volumen|duro|alto)\\b.*") || s.matches(".*\\bbaja\\b.*")) {
            for (int i = 0; i < 2; i++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0);
            return "Listo";
        }
        if (s.matches(".*\\b(silencio|silencia|mute)\\b.*")) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            return "";
        }
        if (s.matches(".*\\b(siguiente|proxima|adelante|salta|cambia)\\b.*")) {
            car.media(android.view.KeyEvent.KEYCODE_MEDIA_NEXT); return "";
        }
        if (s.matches(".*\\b(anterior|atras|repite)\\b.*")) {
            car.media(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS); return "";
        }
        if (s.matches(".*\\b(pausa|pausar|para|detener|deten|stop)\\b.*")) {
            if (am.isMusicActive()) car.media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            return "";
        }
        if (s.matches(".*\\b(reproduce|reproducir|play|sigue|continua|pon musica|musica)\\b.*")) {
            if (s.contains("abre")) { car.openMusic(); return "Abriendo la música"; }
            if (!am.isMusicActive()) car.media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            return "";
        }
        if (s.matches(".*\\b(mapa|navegacion|navegador|waze|maps)\\b.*")) { car.openNav(); return "Abriendo la navegación"; }
        if (s.matches(".*\\b(que hora|la hora)\\b.*")) {
            return "Son las " + new java.text.SimpleDateFormat("h:mm a", new Locale("es", "CO")).format(new java.util.Date());
        }
        if (s.matches(".*\\b(que suena|que cancion|cual cancion)\\b.*")) {
            String np = car.nowPlaying();
            return np == null || np.isEmpty() ? "No sé qué está sonando" : "Suena " + np;
        }
        return "No conozco ese comando sin internet";
    }

    // ───────────────────────── dibujo del botón ─────────────────────────

    /** Animaciones de emoción (assets/voz/<emoción>.webp: 16 cuadros cuadrados en fila). */
    private static final java.util.HashMap<String, android.graphics.Bitmap> STRIPS = new java.util.HashMap<>();
    static final String[] EMOTIONS = {"neutral", "happy", "laughing", "funny", "sad", "angry", "crying", "loving", "embarrassed",
        "surprised", "shocked", "thinking", "winking", "cool", "relaxed", "delicious", "kissy", "confident", "sleepy", "silly", "confused"};

    private static android.graphics.Bitmap strip(Context c, String name) {
        if (STRIPS.containsKey(name)) return STRIPS.get(name);
        android.graphics.Bitmap b;
        try {
            java.io.InputStream in = c.getAssets().open("voz/" + name + ".webp");
            b = android.graphics.BitmapFactory.decodeStream(in);
            in.close();
        } catch (Throwable e) { b = null; }
        STRIPS.put(name, b);
        return b;
    }

    private final class MicView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private final android.graphics.Rect src = new android.graphics.Rect();

        MicView(Context c) { super(c); }
        private Ix3Face avatar;
        int preview = -1;
        boolean greeting;

        private int expression() {
            if (preview >= 0) return preview;
            switch (st) {
                case LISTENING: case OFFLINE: return Ix3Face.LISTEN;
                case CONNECTING: case ACTIVATING: return Ix3Face.CONNECT;
                case THINKING: return Ix3Face.THINK;
                case SPEAKING:
                    for (int i=1; i<EMOTIONS.length; i++)
                        if (EMOTIONS[i].equals(emotion)) return i;
                    return Ix3Face.SPEAK;
                default: return greeting ? Ix3Face.HELLO : 0;
            }
        }

        private void drawFace(Canvas c, float cx, float cy, float rad) {
            if (avatar == null) avatar = new Ix3Face();
            avatar.draw(c,cx,cy,rad,expression());
            if (isShown() && getWindowVisibility() == VISIBLE)
                postInvalidateDelayed(st != St.IDLE || preview >= 0 || greeting ? 40 : 85);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight();
            // La esfera con gestos es el asistente en todos los temas (antes solo en iX3)
            drawFace(c, w / 2, hh / 2, Math.min(w, hh) / 2);
        }
    }
}
