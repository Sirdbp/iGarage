package com.garageos.launcher;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * iGARAGE 1.12.13 · función de cuadro «youtube»: YouTube (m.youtube.com) dentro del cuadro. La página se carga la
 * primera vez que el cuadro la muestra (no gasta datos si nunca se ve). Con el carro en movimiento (más de 5 km/h, o sin
 * datos de velocidad, como la tarjeta de video) se tapa y se pausa: arriba queda «Abrir YouTube», que abre la app.
 */
final class YouTubeCard extends FrameLayout {
    static final String URL = "https://m.youtube.com/";
    private final Main act;
    private final FrameLayout body;
    private final LinearLayout head;
    private final TextView cover;
    private WebView web;
    private boolean shown;

    private final Runnable tick = new Runnable() { public void run() {
        if (!shown) return;
        float v = act.tarjetas.currentKmh();
        boolean moving = Float.isNaN(v) || v > 5;
        cover.setVisibility(moving ? VISIBLE : GONE);
        if (moving && web != null) pauseVideos();
        postDelayed(this, 1000);
    }};

    /** Pausa los videos de la página. evaluateJavascript es de Android 4.4; antes va como dirección «javascript:». */
    private void pauseVideos() {
        String js = "document.querySelectorAll('video').forEach(function(v){v.pause()})";
        if (android.os.Build.VERSION.SDK_INT >= 19) web.evaluateJavascript(js, null);
        else web.loadUrl("javascript:" + js);
    }

    YouTubeCard(Main a, int shape, float rPx) {
        super(a);
        act = a;
        float s = a.s;
        setBackground(new Faro.Card(Main.LIGHT, 20 * s, 8 * s, s));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = a.tv("▶", 13, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(a.round(0xFFFF0033, 6));
        head.addView(logo, new LinearLayout.LayoutParams((int) (26 * s), (int) (18 * s)));
        TextView t = a.tv("YouTube", 15, Main.TEXT, true);
        t.setPadding((int) (8 * s), 0, 0, 0);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView open = a.tv("Abrir YouTube", 12, Main.TEXT, true);
        open.setGravity(Gravity.CENTER);
        open.setPadding((int) (12 * s), 0, (int) (12 * s), 0);
        open.setBackground(a.round(Faro.soft(Main.LIGHT), 14));
        open.setOnClickListener(new OnClickListener() { public void onClick(View v) { openApp(act); } });
        head.addView(open, new LinearLayout.LayoutParams(-2, (int) (28 * s)));
        col.addView(head, new LinearLayout.LayoutParams(-1, (int) (34 * s)));
        body = new Faro.Clip(a);
        body.setBackgroundColor(0xFF0F0F0F);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, 0, 1);
        bl.topMargin = (int) (6 * s);
        col.addView(body, bl);
        cover = a.tv("El video se pausa mientras el carro avanza", 13, Color.WHITE, true);
        cover.setSingleLine(false);
        cover.setGravity(Gravity.CENTER);
        cover.setBackgroundColor(0xF0101216);
        cover.setVisibility(GONE);
        cover.setClickable(true);
        body.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        int p = (int) (8 * s + 12 * s);
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        setPadding(p, (int) (8 * s + 10 * s), p, p);
        if (shape != 0 || rPx >= 0) Faro.clipTo(body, shape == 0 ? 0 : shape, rPx >= 0 ? Math.min(rPx, 14 * s) : 14 * s);
    }

    /** Botón más en la fila de arriba, antes de «Abrir YouTube» (lo usa YouTube en el mapa o a pantalla partida). */
    void addAction(String label, final Runnable run) {
        float s = act.s;
        TextView b = act.tv(label, 12, Main.TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding((int) (12 * s), 0, (int) (12 * s), 0);
        b.setBackground(act.round(Faro.soft(Main.LIGHT), 14));
        b.setOnClickListener(new OnClickListener() { public void onClick(View v) { run.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) (28 * s));
        lp.leftMargin = (int) (6 * s);
        head.addView(b, lp);
    }

    static void openApp(Main a) {
        if (a.launchPkg("com.google.android.youtube")) { a.youtube.close(); return; }
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable e) {
            a.toast("No hay app para abrir YouTube");
        }
    }

    /** El cuadro la muestra o la esconde: la primera vez carga la página; escondida, se pausa. */
    @SuppressLint("SetJavaScriptEnabled")
    void setShown(boolean on) {
        if (on == shown) return;
        shown = on;
        removeCallbacks(tick);
        if (on) {
            if (web == null) {
                try {
                    web = new WebView(act);
                    WebSettings ws = web.getSettings();
                    ws.setJavaScriptEnabled(true);
                    ws.setDomStorageEnabled(true);
                    web.setWebViewClient(new WebViewClient());
                    web.setBackgroundColor(0xFF0F0F0F);
                    web.loadUrl(URL);
                    body.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
                } catch (Throwable e) {   // sin WebView en esta radio: queda el botón para abrir la app
                    web = null;
                    cover.setText("Esta pantalla no puede mostrar YouTube aquí. Toca «Abrir YouTube».");
                    cover.setVisibility(VISIBLE);
                }
            } else web.onResume();
            post(tick);
        } else if (web != null) {
            pauseVideos();
            web.onPause();
        }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(tick);
        if (web != null) { web.destroy(); web = null; }
        shown = false;
    }
}
