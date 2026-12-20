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

/** Parte de {@link Main} (iGARAGE: Main.java partido en piezas). Usa la actividad a través de {@code act}. */
@SuppressWarnings("unused")
final class PantallaCelular {
    final Main act;

    PantallaCelular(Main act) { this.act = act; }

    PhonePanel.Handle phandle;

    boolean phoneOn() { return act.prefs.getBoolean("link_on", false); }

    String linkName() {
        String car = act.prefs.getString("car_name", "");
        return car == null || car.trim().length() == 0 || "Mi vehículo".equals(car) ? "iGARAGE" : "iGARAGE · " + car.trim();
    }

    /** Enciende, apaga o renombra el receptor según el ajuste. */
    void syncLink() {
        try {
            if (phoneOn()) LinkServer.start(act, linkName(), linkListener, act.getPackageName().endsWith(".debug"));
            else LinkServer.stop();
        } catch (Throwable e) { Guard.log("Link: " + e); }
    }

    final LinkServer.Listener linkListener = new LinkServer.Listener() {
        public void onLinkChanged() {
            if (act.ppanel != null) act.ppanel.refresh();
            LinkServer srv = LinkServer.get();
            boolean conn = srv != null && srv.state == LinkServer.CONNECTED;
            if (phandle != null) phandle.setConnected(conn);
            if (!conn) linkBtTried = false;
            else if (act.ppanel != null && act.ppanel.isOpen()) linkWarn();
            // Mirage Glass (2.46): la ventana muestra el celular; si cambió de forma (se conectó, se fue o giró), el
            // inicio se rearma (no con Ajustes o el panel abiertos: se hace en el próximo aviso, llegan cada ~2 s)
            if (act.premium && Prem.mirage() && act.board != null && !act.isFinishing()) {
                boolean busy = act.settingsView != null || (act.ppanel != null && act.ppanel.isOpen()) || act.mirageUi.mirageWallOpen();
                if (!act.mirageUi.mirageShape().equals(act.mgShape) && !busy) act.rebuild();
                else act.mirageUi.renderMirageLink();
                if (conn && act.resumed && !busy && act.mirageUi.mirageShowsPhone()) linkWarn();
            }
        }
        public void onLinkConnected() {
            if (act.isFinishing()) return;
            if (!act.resumed) {
                // iGARAGE estaba detrás (otra app abierta): se trae adelante (permiso REORDER_TASKS, como la vuelta del
                // Bluetooth de la 2.30) y el panel se abre al volver. En Android 10+ el sistema no deja traerla: queda la
                // pestaña en verde.
                act.pendingPhoneOpen = true;
                try { ((android.app.ActivityManager) act.getSystemService(act.ACTIVITY_SERVICE)).moveTaskToFront(act.getTaskId(), 0); }
                catch (Throwable e) { Guard.log("Link: moveTaskToFront " + e); }
                return;
            }
            if (act.premium && Prem.mirage()) { linkBtAudio(); return; }   // Mirage Glass: se ve solo en su ventana (onLinkChanged)
            if (act.settingsView != null) { act.toast(I18n.t("Celular conectado: ábrelo con la pestaña del borde")); return; }
            if (linkBtAudio()) { act.pendingPhoneOpen = true; return; }   // el panel se abre al volver de la app Bluetooth
            openPhonePanel();
        }
    };

    /** Ya se intentó pasar el sonido a Bluetooth en esta conexión del celular. */
    boolean linkBtTried;

    /**
     * «Pasar el sonido al Bluetooth»: apagado de fábrica (r3). En el Picanto el sonido no salía porque el celular no estaba
     * conectado por Bluetooth (Andrés tiene apagada la conexión automática), no por la fuente de audio; abrir la app un
     * instante no conecta nada. Queda para quien lo necesite; «Pasar a Bluetooth al dar play» ya cubre la fuente.
     */
    boolean linkBtOn() { return act.prefs.getBoolean("link_bt_audio", false); }

    /**
     * 2.44 r2: al conectarse el celular, el sonido sale por el Bluetooth del carro solo si la app «Audio Bluetooth» de la
     * pantalla tomó la fuente de audio (en el Picanto había que abrirla a mano). Se abre un instante, como al empezar a
     * sonar por Bluetooth (2.9), y iGARAGE vuelve con el panel. Una vez por conexión; true si la abrió.
     */
    boolean linkBtAudio() {
        if (linkBtTried || !linkBtOn()) return false;
        linkBtTried = true;
        if (act.clwBt) {
            act.trackSource();
            if (act.btRouted) { BtBridge.log("Link: el sonido ya es Bluetooth"); return false; }
        } else if (act.btMusicApp() == null) return false;
        if ("Android Auto".equals(act.curSource) && act.aaRunning()) { BtBridge.log("Link: Android Auto tiene el sonido"); return false; }
        BtBridge.log("Link: celular conectado, se pasa el sonido a Bluetooth");
        return act.openBtAudioApp(false);
    }

    /** Lado del panel del celular: el contrario al del vehículo (así nunca se cruzan). */
    boolean phoneLeft() { return !act.escaner.vehicleLeft(); }

    /** Pone (o quita) el panel y la pestaña del celular; van encima del tema y debajo de Ajustes. */
    void attachPhone() {
        if (act.root == null) return;
        boolean wasOpen = act.ppanel != null && act.ppanel.isOpen(), wasBig = wasOpen && act.ppanel.isExpanded();
        if (phandle != null) { act.root.removeView(phandle); phandle = null; }
        if (act.ppanel != null) { act.ppanel.closeNow(); act.root.removeView(act.ppanel); act.ppanel = null; }
        if (!phoneOn() || act.root.getWidth() <= 0 || act.s <= 0) return;
        boolean left = phoneLeft();
        act.ppanel = new PhonePanel(act, act.s, act.root.getWidth() / act.s, act.root.getHeight() / act.s, left, act.phost);
        int at = act.settingsView != null && act.settingsView.getParent() == act.root ? act.root.indexOfChild(act.settingsView) : -1;
        if (at >= 0) act.root.addView(act.ppanel, at, new FrameLayout.LayoutParams(-1, -1));
        else act.root.addView(act.ppanel, new FrameLayout.LayoutParams(-1, -1));
        // Mirage Glass: el celular ya tiene su ventana en el inicio (la pestaña sobraría encima de ella)
        if (act.prefs.getBoolean("link_handle", true) && !(act.premium && Prem.mirage())) {
            phandle = new PhonePanel.Handle(act, act.s, left, new Runnable() { public void run() { openPhonePanel(); } });
            LinkServer srv = LinkServer.get();
            phandle.setConnected(srv != null && srv.state == LinkServer.CONNECTED);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (26 * act.s), (int) (120 * act.s));
            lp.gravity = (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL;
            at = act.settingsView != null && act.settingsView.getParent() == act.root ? act.root.indexOfChild(act.settingsView) : -1;
            if (at >= 0) act.root.addView(phandle, at, lp);
            else act.root.addView(phandle, lp);
        }
        if (wasOpen) { act.ppanel.open(); if (wasBig) act.ppanel.setExpanded(true); }
    }

    void dumpViewsAt(View v, int x, int y, int depth) {
        if (v.getVisibility() != View.VISIBLE) return;
        int[] o = new int[2];
        v.getLocationOnScreen(o);
        if (x < o[0] || y < o[1] || x >= o[0] + v.getWidth() || y >= o[1] + v.getHeight()) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(v.getClass().getName().replace("com.garageos.launcher.", "")).append(" [").append(o[0]).append(',').append(o[1])
          .append(' ').append(v.getWidth()).append('x').append(v.getHeight()).append("] a=").append(v.getAlpha())
          .append(" layer=").append(v.getLayerType()).append(" tx=").append(v.getTranslationX());
        if (v.getBackground() != null) sb.append(" bg=").append(v.getBackground().getClass().getSimpleName());
        android.util.Log.i("GarageVistas", sb.toString());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) dumpViewsAt(g.getChildAt(i), x, y, depth + 1);
        }
    }

    /** Abre el panel del celular; con el ajuste apagado lleva a Ajustes → Conexión. */
    void openPhonePanel() {
        if (!phoneOn()) { act.showSettings(Main.C_CONN); act.toast(I18n.t("Enciende «Pantalla del celular» para usar iGarage Connect")); return; }
        if (act.settingsView != null) act.closeSettings();
        act.cajon.closeDrawer();
        if (act.vpanel != null && act.vpanel.isOpen()) act.vpanel.closeNow();
        syncLink();
        if (act.ppanel == null) attachPhone();
        if (act.ppanel != null) act.ppanel.open();
        LinkServer srv = LinkServer.get();
        if (srv != null && srv.state == LinkServer.CONNECTED) linkWarn();
    }

    /** El aviso de manejo ya salió desde que se abrió iGARAGE. */
    static boolean linkWarned;

    /**
     * 2.44 r10: la fase 1 no tapa video ni juegos en movimiento (llega con la fase 2), así que la primera vez que se ve un
     * celular conectado desde que se abrió iGARAGE sale un aviso de manejo (Andrés, 2 dic.). Una vez por arranque.
     */
    void linkWarn() {
        if (linkWarned) return;
        linkWarned = true;
        act.h.postDelayed(new Runnable() { public void run() {
            if (act.isFinishing() || ((act.ppanel == null || !act.ppanel.isOpen()) && !act.mirageUi.mirageShowsPhone())) { linkWarned = false; return; }
            new TB(act, Main.dlg()).setTitle("Cuidado al manejar")
                .setMessage("Mientras manejas, usa la pantalla del celular solo para mapas, música y llamadas. No veas videos ni juegues: es peligroso y en muchos países está prohibido.")
                .setPositiveButton("Entendido", null).show();
        } }, 600);
    }
}
