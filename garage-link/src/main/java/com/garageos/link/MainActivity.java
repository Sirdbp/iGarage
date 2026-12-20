package com.garageos.link;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Pantalla principal: buscar la pantalla del carro, transmitir y los permisos de control táctil y giro. */
public final class MainActivity extends Activity implements CastService.Listener, Finder.Listener {

    private static final int REQ_CAPTURE = 1, REQ_NOTIF = 2;
    private static final int BG = 0xFF0B0F16, CARD = 0xFF151B26, ACCENT = 0xFF7FB8FF, TEXT = 0xFFE8EDF5, MUTED = 0xFF98A3B5;

    private Finder finder;
    private List<Finder.Screen> screens = new ArrayList<>();
    private String targetHost, targetName;
    private int targetPort;

    private float dp;
    private LinearLayout root;
    private TextView status, code, delay;
    private LinearLayout screenList;
    private Button stop;
    private TextView touchState, rotateState;
    private Button touchButton, rotateButton;
    private final Button[] quality = new Button[3];

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(20), px(24), px(20), px(24));
        scroll.addView(root);
        setContentView(scroll);
        build();
        finder = new Finder(this, this);
    }

    @Override protected void onResume() {
        super.onResume();
        CastService.setListener(this);
        finder.start();
        refresh();
    }

    @Override protected void onPause() {
        CastService.setListener(null);
        finder.stop();
        super.onPause();
    }

    // ───────────── interfaz ─────────────

    private void build() {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_garage_link);
        head.addView(icon, new LinearLayout.LayoutParams(px(56), px(56)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(px(14), 0, 0, 0);
        titles.addView(text("iGarage Connect", 26, TEXT, true));
        titles.addView(text("Tu celular en la pantalla de iGARAGE", 14, MUTED, false));
        head.addView(titles);
        root.addView(head);

        LinearLayout st = card();
        status = text("", 16, TEXT, true);
        st.addView(status);
        code = text("", 40, ACCENT, true);
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        code.setGravity(Gravity.CENTER);
        code.setPadding(0, px(8), 0, px(4));
        st.addView(code);
        delay = text("", 13, MUTED, false);
        st.addView(delay);
        stop = button("Detener transmisión", v -> stopService(new Intent(this, CastService.class)));
        st.addView(stop);

        LinearLayout sc = card();
        sc.addView(text("Pantallas", 13, MUTED, true));
        screenList = new LinearLayout(this);
        screenList.setOrientation(LinearLayout.VERTICAL);
        sc.addView(screenList);
        LinearLayout row = new LinearLayout(this);
        row.addView(button("Escribir dirección", v -> askAddress()), weight());
        row.addView(button("Punto de acceso", v -> openHotspot()), weight());
        sc.addView(row);
        TextView help = text("En iGARAGE enciende Ajustes → Conexión → Pantalla del celular. El celular y la pantalla deben estar en la misma red Wi-Fi (por ejemplo, el punto de acceso de este celular).", 13, MUTED, false);
        help.setPadding(0, px(8), 0, 0);
        sc.addView(help);

        LinearLayout ctl = card();
        ctl.addView(text("Control táctil", 16, TEXT, true));
        touchState = text("", 13, MUTED, false);
        ctl.addView(touchState);
        touchButton = button("Activar en Accesibilidad", v -> openAccessibility());
        ctl.addView(touchButton);

        LinearLayout rot = card();
        rot.addView(text("Girar y mantener encendida", 16, TEXT, true));
        rotateState = text("", 13, MUTED, false);
        rot.addView(rotateState);
        rotateButton = button("Dar permiso «Mostrar sobre otras apps»", v -> openOverlay());
        rot.addView(rotateButton);
        Switch keep = new Switch(this);
        keep.setText("Mantener la pantalla encendida mientras transmite");
        keep.setTextColor(TEXT);
        keep.setChecked(Quality.keepOn(this));
        keep.setPadding(0, px(8), 0, 0);
        keep.setOnCheckedChangeListener((CompoundButton bt, boolean on) -> {
            Quality.setKeepOn(this, on);
            CastService s = CastService.get();
            if (s != null) s.settingsChanged();
        });
        rot.addView(keep);

        LinearLayout q = card();
        q.addView(text("Calidad del video", 16, TEXT, true));
        q.addView(text("Más baja = más fluido en pantallas sencillas. Se aplica en la próxima transmisión.", 13, MUTED, false));
        LinearLayout qr = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            final int level = i;
            quality[i] = button(Quality.NAMES[i], v -> { Quality.setLevel(this, level); refresh(); });
            qr.addView(quality[i], weight());
        }
        q.addView(qr);

        TextView foot = text("El sonido sale por el Bluetooth del carro, como siempre. Android pide permiso para compartir la pantalla cada vez que transmites. · v" + BuildConfig.VERSION_NAME, 12, MUTED, false);
        foot.setPadding(px(4), px(16), px(4), 0);
        root.addView(foot);
    }

    private void refresh() {
        int st = CastService.state;
        boolean busy = st != CastService.IDLE;
        String s = CastService.status;
        if (!busy && (s == null || s.isEmpty())) s = screens.isEmpty() ? "Buscando iGARAGE…" : "Elige la pantalla del carro";
        status.setText(s);
        code.setText(st == CastService.PAIRING ? CastService.pairCode : "");
        code.setVisibility(st == CastService.PAIRING ? View.VISIBLE : View.GONE);
        String d = "";
        if (st == CastService.LIVE) {
            d = CastService.carVisible ? "A la vista en el carro" : "Panel cerrado en el carro (no se manda video)";
            if (CastService.rttMs >= 0) d += " · " + CastService.rttMs + " ms";
        }
        delay.setText(d);
        delay.setVisibility(d.isEmpty() ? View.GONE : View.VISIBLE);
        stop.setVisibility(busy ? View.VISIBLE : View.GONE);

        screenList.removeAllViews();
        if (!busy) {
            for (final Finder.Screen sc : screens) {
                screenList.addView(button("Transmitir a " + sc.name + "  (" + sc.host + ")", v -> begin(sc.host, sc.port, sc.name)));
            }
            String lh = Quality.prefs(this).getString("last_host", null);
            boolean listed = false;
            for (Finder.Screen sc : screens) if (sc.host.equals(lh)) listed = true;
            if (lh != null && !listed) {
                final String ln = Quality.prefs(this).getString("last_name", lh);
                final int lp = Quality.prefs(this).getInt("last_port", Wire.TCP_PORT);
                screenList.addView(button("Última: " + ln + "  (" + lh + ")", v -> begin(lh, lp, ln)));
            }
            if (screenList.getChildCount() == 0) screenList.addView(text("Buscando iGARAGE en la red…", 14, MUTED, false));
        } else {
            screenList.addView(text(CastService.screenName, 14, TEXT, false));
        }

        if (Build.VERSION.SDK_INT < 24) {
            touchState.setText("Necesita Android 7 o más nuevo. En este celular solo se puede ver la pantalla.");
            touchButton.setVisibility(View.GONE);
        } else if (TouchService.active()) {
            touchState.setText("Activo: toca tu celular desde la pantalla del carro (también Atrás, Inicio y Recientes).");
            touchButton.setText("Apagar en Accesibilidad");
        } else {
            touchState.setText("Se activa una sola vez en Accesibilidad. iGarage Connect solo hace los toques; no lee tu pantalla. Si dice «Ajuste restringido»: Información de la app → ⋮ → Permitir ajustes restringidos.");
            touchButton.setText("Activar en Accesibilidad");
        }
        boolean ov = Overlay.allowed(this);
        rotateState.setText(ov ? "Listo: desde el carro puedes poner el celular en horizontal." :
                "Para girar el celular desde el carro y mantener la pantalla encendida, iGarage Connect necesita «Mostrar sobre otras apps».");
        rotateButton.setVisibility(ov ? View.GONE : View.VISIBLE);

        int ql = Quality.level(this);
        for (int i = 0; i < 3; i++) quality[i].setTextColor(i == ql ? ACCENT : TEXT);
    }

    @Override public void onCastState() { refresh(); }

    @Override public void onScreens(List<Finder.Screen> list) {
        screens = list;
        refresh();
    }

    // ───────────── transmitir ─────────────

    private void begin(String host, int port, String name) {
        targetHost = host;
        targetPort = port;
        targetName = name;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !Quality.prefs(this).getBoolean("asked_notif", false)) {
            Quality.prefs(this).edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            return;
        }
        askCapture();
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] g) {
        super.onRequestPermissionsResult(req, p, g);
        if (req == REQ_NOTIF && targetHost != null) askCapture();
    }

    private void askCapture() {
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        try {
            startActivityForResult(m.createScreenCaptureIntent(), REQ_CAPTURE);
        } catch (Exception e) {
            CastService.status = "Este celular no permite compartir la pantalla";
            refresh();
        }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_CAPTURE) return;
        if (result != RESULT_OK || data == null || targetHost == null) {
            CastService.status = "Android no dio permiso para compartir la pantalla";
            refresh();
            return;
        }
        Intent i = new Intent(this, CastService.class)
                .putExtra(CastService.EXTRA_HOST, targetHost)
                .putExtra(CastService.EXTRA_PORT, targetPort)
                .putExtra(CastService.EXTRA_NAME, targetName)
                .putExtra(CastService.EXTRA_RESULT, result)
                .putExtra(CastService.EXTRA_DATA, data);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }

    private void askAddress() {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_PHONE);
        e.setHint("192.168.43.10");
        String last = Quality.prefs(this).getString("last_host", "");
        e.setText(last);
        new AlertDialog.Builder(this)
                .setTitle("Dirección de la pantalla")
                .setMessage("La ves en iGARAGE: Ajustes → Conexión → Pantalla del celular.")
                .setView(e)
                .setPositiveButton("Transmitir", (d, w) -> {
                    String h = e.getText().toString().trim();
                    int port = Wire.TCP_PORT;
                    int colon = h.lastIndexOf(':');
                    if (colon > 0) {
                        try { port = Integer.parseInt(h.substring(colon + 1)); } catch (NumberFormatException ignored) { }
                        h = h.substring(0, colon);
                    }
                    if (h.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) begin(h, port, h);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void openAccessibility() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) { }
    }

    private void openOverlay() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) { }
    }

    private void openHotspot() {
        Intent[] tries = {
                new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
                new Intent("android.settings.TETHER_SETTINGS"),
                new Intent(Settings.ACTION_WIRELESS_SETTINGS)};
        for (Intent t : tries) {
            try { startActivity(t); return; } catch (Exception ignored) { }
        }
    }

    // ───────────── piezas ─────────────

    private int px(float v) { return Math.round(v * dp); }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1E2636);
        bg.setCornerRadius(px(12));
        bg.setStroke(px(1), 0xFF2C3850);
        b.setBackground(bg);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(8);
        b.setLayoutParams(lp);
        return b;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        lp.topMargin = px(8);
        lp.leftMargin = px(3);
        lp.rightMargin = px(3);
        return lp;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(16), px(14), px(16), px(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(px(18));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(16);
        root.addView(c, lp);
        return c;
    }
}
