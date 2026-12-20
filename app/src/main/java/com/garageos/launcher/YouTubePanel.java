package com.garageos.launcher;

import android.content.DialogInterface;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * YouTube dentro de iGARAGE, en tres lugares:
 * - En el lugar del mapa: ocupa exactamente el cuadro del mapa del tema.
 * - Mapa y YouTube a la vez: la pantalla se parte en dos; a la izquierda el mismo mapa (con la ruta y las
 *   indicaciones, porque es la misma vista que se lleva y se devuelve al cerrar) y a la derecha YouTube.
 * - Pantalla completa.
 * Se elige al abrir YouTube (desde el cajón, la barra o la voz) o fijo en Ajustes → Pantalla de inicio. Arriba de
 * YouTube hay botones para cambiar de lugar sin recargar el video. Como la tarjeta de YouTube, con el carro en
 * movimiento (o sin datos de velocidad) el video se tapa y se pausa.
 */
final class YouTubePanel {
    static final String PKG = "com.google.android.youtube";
    static final int MAP = 0, SPLIT = 1, FULL = 2;
    static final String[] WHERE = {"ask", "map", "split", "full", "app"};
    static final String[] WHERE_LABELS = {"Preguntar", "En el lugar del mapa", "Mapa y YouTube a la vez", "Pantalla completa", "App de YouTube"};

    final Main act;
    private FrameLayout overlay;
    private LinearLayout row;
    private FrameLayout mapHolder;
    private YouTubeCard card;
    int mode = -1;

    // el mapa del tema, prestado mientras está partida la pantalla
    private View movedMap;
    private ViewGroup mapParent;
    private int mapIndex;
    private ViewGroup.LayoutParams mapLp;
    private float mapLeftInset, mapRightInset;

    YouTubePanel(Main act) { this.act = act; }

    boolean isOpen() { return overlay != null; }

    /** Desde los lanzadores: true si se queda en iGARAGE (no hay que abrir la app). */
    boolean intercept(String pkg) {
        if (!PKG.equals(pkg)) return false;
        String w = act.prefs.getString("yt_where", "ask");
        if ("app".equals(w)) return false;
        if ("map".equals(w)) open(MAP);
        else if ("split".equals(w)) open(SPLIT);
        else if ("full".equals(w)) open(FULL);
        else ask();
        return true;
    }

    void ask() {
        String[] opts = new String[4];
        for (int i = 0; i < 4; i++) opts[i] = I18n.t(WHERE_LABELS[i + 1]);
        new TB(act, Main.dlg())
            .setTitle(I18n.t("¿Dónde abrir YouTube?"))
            .setItems(opts, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w == 3) YouTubeCard.openApp(act); else open(w);
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    void open(int m) {
        if (act.root == null) return;
        if (m == MAP && !mapShown()) {
            act.toast(I18n.t("Este inicio no tiene mapa a la vista: YouTube va en pantalla completa"));
            m = FULL;
        }
        if (overlay == null) build();
        mode = m;
        layout();
        card.setShown(true);
    }

    private boolean mapShown() { return act.liveMap != null && act.liveMap.isShown() && act.liveMap.getWidth() > 0; }

    private void build() {
        float s = act.s;
        overlay = new FrameLayout(act);
        overlay.setClickable(true);       // no deja tocar lo de atrás
        row = new LinearLayout(act);
        mapHolder = new FrameLayout(act);
        row.addView(mapHolder, new LinearLayout.LayoutParams(0, -1, 1));
        card = new YouTubeCard(act, 0, -1);
        card.addAction(I18n.t("Mapa"), new Runnable() { public void run() { open(MAP); } });
        card.addAction(I18n.t("Dividir"), new Runnable() { public void run() { open(SPLIT); } });
        card.addAction(I18n.t("Completa"), new Runnable() { public void run() { open(FULL); } });
        card.addAction("✕", new Runnable() { public void run() { close(); } });
        row.addView(card, new LinearLayout.LayoutParams(0, -1, 1));
        overlay.addView(row, new FrameLayout.LayoutParams(-1, -1));
        act.root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        overlay.setPadding(0, 0, 0, 0);
        int pad = (int) (6 * s);
        row.setPadding(pad, pad, pad, pad);
    }

    private void layout() {
        restoreMap();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        overlay.setBackgroundColor(mode == MAP ? 0 : Main.BG);
        if (mode == MAP) {
            Rect r = rectInRoot(cardOf(act.liveMap));
            // mapa de fondo (iX3, Mirage…): solo la parte que se ve, sin el panel de al lado ni las barras
            r.left += Math.round(act.liveMap.leftInset());
            r.right -= Math.round(act.liveMap.rightInset());
            int H = act.root.getHeight();
            if (r.height() > H * 0.85f) { r.top += Math.round(H * 0.09f); r.bottom -= Math.round(H * 0.12f); }
            lp = new FrameLayout.LayoutParams(r.width(), r.height(), Gravity.TOP | Gravity.LEFT);
            lp.leftMargin = r.left;
            lp.topMargin = r.top;
            row.setPadding(0, 0, 0, 0);
        } else {
            int pad = (int) (6 * act.s);
            row.setPadding(pad, pad, pad, pad);
        }
        mapHolder.setVisibility(mode == SPLIT ? View.VISIBLE : View.GONE);
        if (mode == SPLIT) borrowMap();
        overlay.setLayoutParams(lp);
        overlay.bringToFront();
    }

    /** El cuadro que rodea al mapa (el mapa va dentro de una tarjeta con sus botones): el más grande que es solo del mapa. */
    private View cardOf(View map) {
        View v = map;
        while (v.getParent() instanceof ViewGroup && v.getParent() != act.root) {
            ViewGroup p = (ViewGroup) v.getParent();
            if (p.getWidth() > map.getWidth() * 1.25f || p.getHeight() > map.getHeight() * 1.25f) break;
            v = p;
        }
        return v;
    }

    private Rect rectInRoot(View v) {
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        act.root.getLocationInWindow(b);
        return new Rect(a[0] - b[0], a[1] - b[1], a[0] - b[0] + v.getWidth(), a[1] - b[1] + v.getHeight());
    }

    private void borrowMap() {
        mapHolder.removeAllViews();
        View map = act.liveMap;
        if (map == null || !(map.getParent() instanceof ViewGroup)) {
            TextView t = act.tv(I18n.t("Este inicio no tiene mapa"), 15, Main.MUTED, false);
            t.setGravity(Gravity.CENTER);
            mapHolder.addView(t, new FrameLayout.LayoutParams(-1, -1));
            return;
        }
        mapParent = (ViewGroup) map.getParent();
        mapIndex = mapParent.indexOfChild(map);
        mapLp = map.getLayoutParams();
        mapParent.removeView(map);
        movedMap = map;
        // en su mitad el mapa no tiene paneles encima: la flecha va al centro
        mapLeftInset = act.liveMap.leftInset(); mapRightInset = act.liveMap.rightInset();
        act.liveMap.setLeftInset(0); act.liveMap.setRightInset(0);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.rightMargin = (int) (6 * act.s);
        mapHolder.addView(map, lp);
    }

    private void restoreMap() {
        if (movedMap == null) return;
        View m = movedMap;
        movedMap = null;
        try {
            ((ViewGroup) m.getParent()).removeView(m);
            mapParent.addView(m, Math.min(mapIndex, mapParent.getChildCount()), mapLp);
            if (m instanceof LiveMapView) { ((LiveMapView) m).setLeftInset(mapLeftInset); ((LiveMapView) m).setRightInset(mapRightInset); }
        } catch (Throwable e) { Guard.soft(e); }
        mapParent = null;
    }

    void close() {
        if (overlay == null) return;
        restoreMap();
        try { act.root.removeView(overlay); } catch (Throwable e) { Guard.soft(e); }
        overlay = null; row = null; mapHolder = null; card = null;
        mode = -1;
    }

    /** Antes de rehacer el inicio (cambio de tema, giro...): el mapa vuelve a su cuadro y YouTube se cierra. */
    void beforeRebuild() { close(); }

    void onPause() { if (card != null) card.setShown(false); }
    void onResume() { if (card != null) card.setShown(true); }
}
