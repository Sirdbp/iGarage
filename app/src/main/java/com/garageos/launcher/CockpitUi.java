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
final class CockpitUi {
    final Main act;

    CockpitUi(Main act) { this.act = act; }


    // (vive en MirageUi.java)

    // ───────────────────────── tema premium «Sport Cockpit» (2.40, Bloque 26) ─────────────────────────
    // Horizontal: barra de arriba (Android Auto y CarPlay a la izquierda; Wi-Fi, Bluetooth y Ajustes a la derecha); la
    // barra de apps a la izquierda (de fábrica), a la derecha o abajo; el tablero en píldora y debajo el reproductor y
    // los próximos mantenimientos (el reproductor a la izquierda de fábrica; se cambian de lado). Vertical: la píldora
    // arriba y las dos tarjetas apiladas.
    // La píldora es un carrusel (CenterPager) con la página del mapa y, con «Mapa y video», la del video. La página del
    // mapa tiene dos vistas: Cabina (velocímetro, logo y el mapa en un círculo) y Mapa (el mapa llena la píldora y el
    // velocímetro queda chico abajo a la izquierda). Es el mismo LiveMapView del tamaño de la píldora: en Cabina solo
    // se ve por el hueco de una máscara (Cockpit.Mask) y el carro se centra en ese hueco (setFocus); al deslizar, el
    // hueco crece hasta la píldora cuadro a cuadro, sin rearmar nada (Android 4.2 del Picanto).

    private String ckDock = "left";
    /** Dentro de la píldora de adentro (unidades del lienzo): diámetro de los círculos, centros y la pestaña. */
    float ckD, ckGx, ckMx, ckCy, ckLogoL, ckLogoY, ckTabW, ckTabH;
    /** 0 = Cabina, 1 = Mapa (cambia mientras se anima). */
    float ckMorph;
    Bitmap ckPillBmp;

    void cockpitMetrics() {
        float W0 = act.auroraUi.premW(), H = act.boardH, m = 12, gap = 14;
        act.premHeadH = 0;
        act.premWide = false;
        String d = act.noDock ? "none" : act.prefs.getString("ck_dock", "left");
        if (!"left".equals(d) && !"right".equals(d) && !"bottom".equals(d) && !"none".equals(d)) d = "left";
        ckDock = d;
        act.ckPlayerLeft = !"right".equals(act.prefs.getString("ck_player", "left"));
        act.ckTopH = 38;
        act.cbTopH = act.ckTopH;   // las píldoras de Android Auto y CarPlay (carbProj) toman de aquí su radio
        float top = 8 + act.ckTopH + 10;
        boolean side = "left".equals(d) || "right".equals(d);
        act.ckRailW = side ? (act.vertical ? 80 : 76) : 0;
        act.ckRailX = "right".equals(d) ? W0 - m - act.ckRailW : m;
        float x0 = "left".equals(d) ? m + act.ckRailW + m : m, x1 = "right".equals(d) ? W0 - m - act.ckRailW - m : W0 - m;
        boolean bottomDock = "bottom".equals(d);
        act.premPillH = bottomDock ? (act.vertical ? 76 : 64) : 0;
        act.ckDockH = act.premPillH; act.ckDockX = x0; act.ckDockW = x1 - x0; act.ckDockY = H - 8 - act.ckDockH;
        act.dockTop = bottomDock ? act.ckDockY : H;
        float bottom = bottomDock ? act.ckDockY - 12 : H - m;
        act.ckRailY = top; act.ckRailH = H - m - top;
        act.ckBodyX = x0; act.ckBodyY = top; act.ckBodyW = x1 - x0; act.ckBodyH = bottom - top;
        float bw = act.ckBodyW;
        if (!act.vertical) {
            float cardH = Math.max(150, Math.min(190, Math.round(act.ckBodyH * 0.32f)));
            act.ckPX = x0; act.ckPY = top; act.ckPW = bw; act.ckPH = act.ckBodyH - gap - cardH;
            act.ckIns = Math.max(10, Math.min(16, act.ckPH * 0.045f));
            // los dos círculos y el logo tienen que caber a lo ancho (píldora de adentro ≥ 2,3 veces su alto)
            float maxIn = (act.ckPW - 2 * act.ckIns) / 2.3f;
            if (act.ckPH - 2 * act.ckIns > maxIn) { act.ckPH = maxIn + 2 * act.ckIns; cardH = act.ckBodyH - gap - act.ckPH; }
            float cy = top + act.ckPH + gap;
            float cw = act.showPlayer ? (bw - gap) / 2 : 0;
            act.ckPlW = cw; act.ckPlH = cardH; act.ckPlY = cy;
            act.ckMtW = act.showPlayer ? bw - gap - cw : bw; act.ckMtH = cardH; act.ckMtY = cy;
            act.ckPlX = act.ckPlayerLeft ? x0 : x0 + bw - cw;
            act.ckMtX = !act.showPlayer ? x0 : act.ckPlayerLeft ? x0 + cw + gap : x0;
        } else {
            // vertical: a lo ancho manda (los dos círculos y el logo en fila); las tarjetas apiladas y todo centrado
            act.ckIns = 12;
            float inH = Math.min(330, (bw - 2 * act.ckIns) / 2.3f);
            act.ckPW = bw; act.ckPH = inH + 2 * act.ckIns; act.ckPX = x0;
            // la altura que sobra (pantallas altas) va a las tarjetas: el reproductor hasta 300 y los mantenimientos
            // (hasta tres con lo que falta) con el resto, hasta 520; lo que todavía sobre queda arriba y abajo
            float rest = act.ckBodyH - act.ckPH - (act.showPlayer ? 2 : 1) * gap;
            float plH = act.showPlayer ? Math.max(160, Math.min(300, rest * 0.42f)) : 0;
            float mtH = Math.max(160, Math.min(520, rest - plH));
            float total = act.ckPH + (act.showPlayer ? 2 : 1) * gap + plH + mtH;
            act.ckPY = top + Math.max(0, (act.ckBodyH - total) / 2);
            float cy = act.ckPY + act.ckPH + gap;
            act.ckPlX = act.ckMtX = x0; act.ckPlW = act.ckMtW = bw;
            act.ckPlH = plH; act.ckMtH = mtH;
            if (act.showPlayer) {
                if (act.ckPlayerLeft) { act.ckPlY = cy; act.ckMtY = cy + plH + gap; }   // «izquierda» = primero (arriba)
                else { act.ckMtY = cy; act.ckPlY = cy + mtH + gap; }
            } else { act.ckPlW = 0; act.ckMtY = cy; }
        }
        // la píldora de adentro es la tarjeta del mapa (el carrusel)
        act.mapX = act.ckPX + act.ckIns; act.mapY = act.ckPY + act.ckIns; act.mapW = act.ckPW - 2 * act.ckIns; act.mapH = act.ckPH - 2 * act.ckIns;
        ckD = act.mapH * 0.90f;
        ckCy = act.mapH / 2;
        ckGx = act.mapH / 2;
        ckMx = act.mapW - act.mapH / 2;
        // el disco del logo (70 % de su vista; el resto es el resplandor), chico para darle espacio a los círculos
        float free = ckMx - ckGx - ckD;
        ckLogoL = Math.max(60, Math.min(act.mapH * 0.44f, free / 0.78f));
        ckLogoY = act.mapH * 0.45f;
        ckTabH = 34;
        ckTabW = Math.max(190, Math.min(340, ckMx - ckGx - ckD * 0.45f));
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
    }

    void buildCockpit() {
        act.premHeadViews.clear();
        act.faroGauge = null; act.faroBar = null; act.faroWxIc = null; act.faroMaintBox = null; act.faroPillTv = null; act.faroPillIc = null;
        act.carbMaintBox = null; act.carbSetOpen = null;
        act.cdMaintBox = null; act.cdPlayerOuter = null; act.cdPlayerTab = null; act.cdMapShadow = null;
        act.cdPosTv = null; act.cdDurTv = null; act.cdVolTv = null; act.cdCityTv = null; act.cdTopWxTv = null; act.cdTopWxIc = null; act.cdTopWx = null;
        act.cdWxIc = null; act.cdWxDays = null;
        act.ckGauge = null; act.ckLogo = null; act.ckRing = null; act.ckHoleMask = null; act.ckTap = null; act.ckDot = null; act.ckMapUi = null;
        act.ckMaintBox = null; act.ckWxIc = null; act.ckWxTv = null; act.ckCityTv = null;
        if (act.ckAnim != null) { act.ckAnim.cancel(); act.ckAnim = null; }
        // la velocidad va en el velocímetro; estos no se ven, pero showSpeed los actualiza
        act.speedTv = act.tv("0", 12, Main.TEXT, true);
        act.gpsDot = new View(act);
        act.gpsTv = act.tv("GPS", 11, Main.MUTED, false);
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 13, Main.MUTED, true);
        act.chipTv = null;
        act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null;
        buildCockpitTop();
        if (act.ckRailW > 0) buildCockpitRail();
        // el fondo de la píldora (con margen para el brillo o la sombra); las máscaras lo usan para tapar las curvas
        float gm = 12;
        View holder = new View(act);
        float f = Math.min(1f, 1.6f / Math.max(1f, act.s));   // pantallas densas: a menor resolución (menos memoria)
        int bw = Math.round((act.ckPW + 2 * gm) * act.s * f), bh = Math.round((act.ckPH + 2 * gm) * act.s * f);
        ckPillBmp = Cockpit.pillBitmap(bw, bh, gm * act.s * f, act.ckIns * act.s * f, act.s * f, Main.LIGHT, Main.RED);
        if (ckPillBmp != null) holder.setBackground(new android.graphics.drawable.BitmapDrawable(act.getResources(), ckPillBmp));
        act.place(act.board, holder, act.ckPX - gm, act.ckPY - gm, act.ckPW + 2 * gm, act.ckPH + 2 * gm);
        act.tarjetas.buildAaCard();
        FrameLayout stage = act.centerPager != null && act.centerPager.getChildCount() > 0 ? (FrameLayout) act.centerPager.getChildAt(0)
            : act.mapCardView instanceof FrameLayout ? (FrameLayout) act.mapCardView : null;
        if (stage != null) buildCockpitStage(stage, holder);
        // encima del carrusel: las curvas de la píldora (fijas, también mientras pasa el video) y la pestaña
        Cockpit.Mask edge = new Cockpit.Mask(act, ckPillBmp, holder, act.premBg, act.premBgHolder);
        act.place(act.board, edge, act.mapX, act.mapY, act.mapW, act.mapH);
        edge.setHole(0, 0, act.mapW * act.s, act.mapH * act.s, act.mapH / 2 * act.s);
        buildCockpitTab();
        if (act.showPlayer && act.ckPlW > 0) buildCockpitPlayer(act.ckPlX, act.ckPlY, act.ckPlW, act.ckPlH);
        else { act.trackTv = null; act.artistTv = null; act.sourceTv = null; act.timePosTv = null; act.playerArt = null; act.playIc = null; }
        buildCockpitMaint(act.ckMtX, act.ckMtY, act.ckMtW, act.ckMtH);
        if ("bottom".equals(ckDock)) buildCockpitDockRow();
        act.aceite.updateOilBadge();
        renderCockpitWx();
        act.tarjetas.updateMapTag();   // el estado del GPS en el círculo del mapa
    }

    /** Barra de arriba: Android Auto y CarPlay a la izquierda; Wi-Fi, Bluetooth y Ajustes a la derecha. */
    void buildCockpitTop() {
        float W0 = act.auroraUi.premW(), x = 12, xr = W0 - 12, w = xr - x, y = 8;
        act.topSpeedTv = null; act.topOilTv = null; act.topIconName = null; act.weatherBox = null;
        act.topNavPill = null; act.topNavIc = null; act.topNavDistTv = null;
        act.greetTv = act.tv("", 13, Main.MUTED, false);   // no se muestra (el reloj lo actualiza)
        LinearLayout proj = new LinearLayout(act);
        proj.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        String cm = act.prefs.getString("conn_buttons", "both");
        act.aaBtnTv = null; act.aaSubTv = null; act.cpSubTv = null;
        if ("both".equals(cm) || "aa".equals(cm)) {
            LinearLayout aa = act.carbonoUi.carbProj("navigation", "Android Auto", true);
            act.aaBtnTv = (TextView) aa.getTag();
            act.aaSubTv = act.aaBtnTv;
            proj.addView(aa, new LinearLayout.LayoutParams(-2, (int) (act.ckTopH * act.s)));
            aa.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.inicioPred.openAndroidAuto(); } });
            aa.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.chooseConnection(null); return true; } });
        }
        if ("both".equals(cm) || "cp".equals(cm)) {
            LinearLayout cp = act.carbonoUi.carbProj("phone_iphone", "CarPlay", false);
            act.cpSubTv = (TextView) cp.getTag();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) (act.ckTopH * act.s));
            lp.leftMargin = (int) (8 * act.s);
            proj.addView(cp, lp);
            cp.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openCarPlay(); } });
            cp.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("carplay", "CarPlay"); return true; } });
        }
        act.place(act.board, proj, x, y, w * 0.6f, act.ckTopH);

        LinearLayout right = new LinearLayout(act);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.addCarData(right);
        act.wifiIc = null;
        act.btIc = null;
        if (act.prefs.getBoolean("status_icons", true)) {
            act.wifiIc = act.statusIcon(right, "wifi", new Runnable() { public void run() { act.toggleWifi(); } },
                new Runnable() { public void run() { act.openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { act.openSystemSettings(); } }); } });
            act.btIc = act.statusIcon(right, "bluetooth", new Runnable() { public void run() { act.toggleBt(); } },
                new Runnable() { public void run() {
                    if (act.clwBt) act.inicioPred.openSlot(1);
                    else act.openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { act.inicioPred.openSlot(1); } });
                } });
        }
        if (act.noDock) {
            FrameLayout apps = act.faroUi.faroIconBtn(Faro.I_APPS, 34, 16, Faro.tile(Main.LIGHT));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams((int) (34 * act.s), (int) (34 * act.s));
            alp.leftMargin = (int) (10 * act.s);
            right.addView(apps, alp);
            apps.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.cajon.openDrawer(); } });
        }
        FrameLayout gear = act.circleIcon("settings", 34, 18, 0);
        GradientDrawable gd = act.round(Faro.tile(Main.LIGHT), 17);
        gd.setStroke(Math.max(1, (int) act.s), Main.LIGHT ? 0x14000000 : 0x14FFFFFF);
        gear.setBackground(gd);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams((int) (34 * act.s), (int) (34 * act.s));
        glp.leftMargin = (int) (10 * act.s);
        right.addView(gear, glp);
        gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openSettings(); } });
        act.premTopRow = right;
        act.place(act.board, right, x + w * 0.6f, y, w * 0.4f, act.ckTopH);
    }

    /** Barra de apps a un costado: una tarjeta alta con los botones de arriba abajo (si no caben, se desliza). */
    void buildCockpitRail() {
        final int n = act.dockCount;
        FrameLayout card = act.faroUi.faroCard(act.ckRailX, act.ckRailY, act.ckRailW, act.ckRailH);
        float avail = act.ckRailH - 16, item = Math.max(54, Math.min(84, avail / Math.max(1, n)));
        boolean label = act.dockLabels && item >= 62;
        float isz = Math.min((label ? 28 : 32) * act.cardsUi.cardsIconK(), item - (label ? 30 : 16));
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER);
        for (int i = 0; i < n; i++) list.addView(act.cardsUi.cardsDockItem(i, isz, label), new LinearLayout.LayoutParams(-1, (int) (item * act.s)));
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(true);
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        if (n * item <= avail) list.setMinimumHeight((int) (avail * act.s));
        act.place(card, sv, 0, 8, act.ckRailW, avail);
    }

    /** Barra de apps abajo: una tarjeta a lo ancho con los botones repartidos. */
    void buildCockpitDockRow() {
        final int n = act.dockCount;
        FrameLayout card = act.faroUi.faroCard(act.ckDockX, act.ckDockY, act.ckDockW, act.ckDockH);
        boolean label = act.dockLabels && act.ckDockH >= 60;
        float isz = Math.min((label ? 26 : 32) * act.cardsUi.cardsIconK(), act.ckDockH - (label ? 28 : 14));
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < n; i++) row.addView(act.cardsUi.cardsDockItem(i, isz, label), new LinearLayout.LayoutParams(0, -1, 1f));
        act.place(card, row, 4, 0, act.ckDockW - 8, act.ckDockH);
    }

    /**
     * La página del mapa del carrusel: el mapa (ya puesto) queda debajo de la máscara con el hueco, el aro, el logo y el
     * velocímetro; lo que va sobre el mapa (buscador, botones, guía) pasa a una capa que solo se ve en la vista Mapa.
     */
    void buildCockpitStage(FrameLayout stage, View holder) {
        act.ckMapUi = new FrameLayout(act);
        List<View> kids = new ArrayList<View>();
        for (int i = 0; i < stage.getChildCount(); i++) { View v = stage.getChildAt(i); if (v != act.liveMap) kids.add(v); }
        for (View v : kids) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            stage.removeView(v);
            act.ckMapUi.addView(v, lp);
        }
        float r = act.mapH / 2;
        // la guía de navegación y el aviso de cámara, adentro de las curvas de la píldora
        if (act.navHud != null && act.navHud.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) act.navHud.getLayoutParams();
            lp.leftMargin = (int) (r * 0.84f * act.s);
            lp.width = (int) ((act.mapW - 2 * r * 0.84f) * act.s);
            act.navHud.setLayoutParams(lp);
        }
        if (act.camBadgeTv != null && act.camBadgeTv.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) act.camBadgeTv.getLayoutParams();
            lp.leftMargin = (int) (r * 0.84f * act.s);
            act.camBadgeTv.setLayoutParams(lp);
        }
        act.ckHoleMask = new Cockpit.Mask(act, ckPillBmp, holder, act.premBg, act.premBgHolder);
        act.place(stage, act.ckHoleMask, 0, 0, act.mapW, act.mapH);
        act.ckRing = new Cockpit.Ring(act, act.s, Main.LIGHT, Main.RED);
        act.place(stage, act.ckRing, 0, 0, act.mapW, act.mapH);
        act.ckLogo = new Cockpit.Logo(act, act.asset("logo.png"), Main.LIGHT, Main.RED);
        act.place(stage, act.ckLogo, act.mapW / 2 - ckLogoL / 2, ckLogoY - ckLogoL / 2, ckLogoL, ckLogoL);
        act.ckGauge = new Cockpit.Gauge(act, act.s);
        act.ckGauge.setTheme(Main.LIGHT, Main.RED, Main.TEXT, Main.MUTED);
        act.ckGauge.setUnit(act.tarjetas.useMph());
        act.place(stage, act.ckGauge, ckGx - ckD / 2, ckCy - ckD / 2, ckD, ckD);
        if (!act.carSpeed) act.ckGauge.setAlpha(0.35f);
        act.ckGauge.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.ckWide) ckSetWide(false, true); } });   // el chico (vista Mapa) vuelve a Cabina
        // sin posición el mapa del círculo queda negro: el ícono de ubicación y el estado del GPS (como «--» en el velocímetro)
        act.ckEmpty = new LinearLayout(act);
        act.ckEmpty.setOrientation(LinearLayout.VERTICAL);
        act.ckEmpty.setGravity(Gravity.CENTER);
        float ei = Math.max(28, ckD * 0.16f);
        Faro.Icon eic = new Faro.Icon(act, Faro.I_LOCATE, Main.RED);
        eic.setStroke(1.6f);
        act.ckEmpty.addView(eic, new LinearLayout.LayoutParams((int) (ei * act.s), (int) (ei * act.s)));
        act.ckEmptyTv = act.tv("Buscando GPS…", Math.max(13, ckD * 0.06f), Main.MUTED, false);
        act.ckEmptyTv.setGravity(Gravity.CENTER);
        act.ckEmptyTv.setPadding(0, (int) (ckD * 0.04f * act.s), 0, 0);
        act.ckEmpty.addView(act.ckEmptyTv, new LinearLayout.LayoutParams(-1, -2));
        act.place(stage, act.ckEmpty, ckMx - ckD * 0.36f, ckCy - ckD * 0.3f, ckD * 0.72f, ckD * 0.6f);
        act.ckEmptyTv.setSingleLine(false);
        act.ckEmptyTv.setMaxLines(2);   // «Sin permiso de ubicación · toca aquí» va en dos líneas
        // tocar el mapa redondo lo agranda (en la vista Mapa, tocarlo entra a «Explorar» como siempre)
        act.ckTap = new View(act);
        act.place(stage, act.ckTap, ckMx - ckD / 2, ckCy - ckD / 2, ckD, ckD);
        act.ckTap.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { ckSetWide(true, true); } });
        act.ckTap.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.tarjetas.showMapDiag(); return true; } });
        stage.addView(act.ckMapUi, new FrameLayout.LayoutParams(-1, -1));
        act.ckWide = act.prefs.getBoolean("ck_wide", false);
        ckApply(act.ckWide ? 1f : 0f);
        ckFinish();
        if (act.centerPager != null) {
            act.centerPager.setDotsBottom((ckTabH * 0.62f + 10) * act.s);
            act.centerPager.setGate(new CenterPager.Gate() {
                public boolean handles(int dir) {
                    if (act.centerPager == null || act.centerPager.getChildCount() < 2) return true;
                    if (dir > 0) return !act.ckWide;        // Cabina → Mapa
                    if (act.ckWide) return true;             // Mapa → Cabina
                    ckSetWide(true, false);              // Cabina → (hacia atrás) Video: entra con el mapa grande detrás
                    return false;
                }
                public void go(int dir) {
                    if (act.centerPager == null || act.centerPager.getChildCount() < 2) ckSetWide(!act.ckWide, true);
                    else ckSetWide(dir > 0, true);
                }
            });
            act.centerPager.setVirtualDots(ckDots(), ckDotIndex());
        }
    }

    int ckDots() { return act.centerPager != null && act.centerPager.getChildCount() > 1 ? 3 : 2; }
    int ckDotIndex() { return act.centerPager != null && act.centerPager.page() == 1 ? 2 : act.ckWide ? 1 : 0; }

    /** El carrusel cambió de página: al volver del video hacia adelante (deslizar a la izquierda) se llega a Cabina. */
    void ckOnPage(int p) {
        if (act.ckHoleMask == null || act.centerPager == null) return;
        if (p == 0 && act.centerPager.lastDir() > 0 && act.ckWide) ckSetWide(false, true);
        act.centerPager.setVirtualDots(ckDots(), ckDotIndex());
    }

    /** Cabina (0) → Mapa (1): el hueco, el aro, el centro del mapa, el velocímetro y el logo, cuadro a cuadro. */
    void ckApply(float t) {
        ckMorph = t;
        float W = act.mapW, H = act.mapH, D = ckD;
        float l = (ckMx - D / 2) * (1 - t), tp = (ckCy - D / 2) * (1 - t);
        float rt = (ckMx + D / 2) + (W - ckMx - D / 2) * t, bt = (ckCy + D / 2) + (H - ckCy - D / 2) * t;
        float rad = Math.min(rt - l, bt - tp) / 2;
        if (act.ckHoleMask != null) act.ckHoleMask.setHole(l * act.s, tp * act.s, rt * act.s, bt * act.s, rad * act.s);
        if (act.ckRing != null) act.ckRing.set(l * act.s, tp * act.s, rt * act.s, bt * act.s, rad * act.s, 1 - t);
        if (act.liveMap != null) act.liveMap.setHoleFocus(l * act.s, tp * act.s, rt * act.s, bt * act.s);
        if (act.ckGauge != null) {
            // chico abajo a la izquierda, adentro de la curva de la píldora
            float small = H * 0.42f, sc = 1 + (small / D - 1) * t;
            act.ckGauge.setScaleX(sc);
            act.ckGauge.setScaleY(sc);
            act.ckGauge.setTranslationY(H * 0.19f * t * act.s);
        }
        if (act.ckLogo != null) {
            float a = Math.max(0f, 1f - t * 1.7f);
            act.ckLogo.setAlpha(a);
            act.ckLogo.setScaleX(1 - 0.3f * t);
            act.ckLogo.setScaleY(1 - 0.3f * t);
            act.ckLogo.setVisibility(a <= 0.01f ? View.INVISIBLE : View.VISIBLE);
        }
        if (act.ckMapUi != null) {
            float a = Math.max(0f, (t - 0.6f) / 0.4f);
            act.ckMapUi.setAlpha(a);
            act.ckMapUi.setVisibility(a <= 0.01f ? View.GONE : View.VISIBLE);
        }
        if (act.ckTap != null) act.ckTap.setVisibility(t < 0.01f ? View.VISIBLE : View.GONE);
        if (act.ckEmpty != null) act.ckEmpty.setAlpha(Math.max(0f, 1f - t * 2f));   // solo en Cabina
        // en Cabina, tocar fuera del círculo no debe entrar a «Explorar» en el mapa escondido
        if (act.ckHoleMask != null) {
            act.ckHoleMask.setClickable(t < 0.5f);
            // en Mapa el hueco es toda la píldora: las curvas las tapa la máscara fija de encima
            act.ckHoleMask.setVisibility(t >= 0.999f ? View.INVISIBLE : View.VISIBLE);
            act.ckHoleMask.setLive(t > 0.001f && t < 0.999f);
        }
    }

    /** Al terminar: la atribución del mapa adentro del círculo (Cabina) o abajo a la derecha (Mapa). */
    void ckFinish() {
        if (act.liveMap == null) return;
        // Mapa: abajo, entre la pestaña y la curva derecha de la píldora
        // 2.41: con el mapa sin conexión la atribución es más ancha que el círculo y se cortaba: ahora tiene un ancho máximo
        if (act.ckWide) act.liveMap.setAttributionCentered(((act.mapW / 2 + ckTabW / 2) + (act.mapW - 80)) / 2 * act.s, (act.mapH - 24) * act.s,
            Math.max(60, (act.mapW - 80) - (act.mapW / 2 + ckTabW / 2) - 16) * act.s);
        else act.liveMap.setAttributionCentered(ckMx * act.s, (ckCy + ckD * 0.33f) * act.s, ckD * 0.66f * act.s);
        act.liveMap.setZoomBias(act.ckWide ? 0 : -1);
    }

    void ckSetWide(boolean wide, boolean animate) {
        if (act.ckHoleMask == null) return;
        act.ckWide = wide;
        act.prefs.edit().putBoolean("ck_wide", wide).apply();
        if (act.ckAnim != null) { act.ckAnim.cancel(); act.ckAnim = null; }
        if (act.centerPager != null) act.centerPager.setVirtualDots(ckDots(), ckDotIndex());
        final float from = ckMorph, to = wide ? 1f : 0f;
        if (!animate || from == to) { ckApply(to); ckFinish(); return; }
        final android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(AuroraUi.dur(420));
        a.setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f));
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator va) {
                ckApply(from + (to - from) * (Float) va.getAnimatedValue());
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator an) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (cancelled) return;
                ckApply(to);
                ckFinish();
                if (act.ckAnim == a) act.ckAnim = null;
            }
        });
        act.ckAnim = a;
        a.start();
    }

    /** Navegación con guía: la píldora pasa sola a la vista Mapa (también desde el video). */
    void cockpitShowMap() {
        if (act.ckHoleMask == null) return;
        if (act.centerPager != null && act.centerPager.page() != 0) act.centerPager.setPage(0);
        if (!act.ckWide) ckSetWide(true, true);
    }

    /** Arriba al centro: la ciudad y, debajo, el estado del GPS o «Ir a…». A la derecha, centrar y zoom. */
    void buildCockpitMapTop(FrameLayout card) {
        FrameLayout box = new FrameLayout(act);
        act.place(card, box, 0, 0, act.mapW, act.mapH);
        LinearLayout blk = new LinearLayout(act);
        blk.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pd = act.round(Main.LIGHT ? 0xF2FFFFFF : 0xEB1B1C22, 16);
        pd.setStroke(Math.max(1, (int) act.s), Main.LIGHT ? 0x14000000 : 0x1AFFFFFF);
        blk.setBackground(pd);
        blk.setPadding((int) (12 * act.s), 0, (int) (12 * act.s), 0);
        act.faroPillIc = new Faro.Icon(act, Faro.I_SEARCH, Main.TEXT);
        blk.addView(act.faroPillIc, new LinearLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s)));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (10 * act.s), 0, 0, 0);
        act.ckCityTv = act.tv("Mapa", 15, Main.TEXT, true);
        col.addView(act.ckCityTv);
        act.faroPillTv = act.tv("", 11, Main.MUTED, false);
        act.faroPillTv.setPadding(0, (int) (2 * act.s), 0, 0);
        col.addView(act.faroPillTv);
        blk.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        float bw = Math.max(170, Math.min(300, act.mapW - 2 * act.mapH * 0.62f));
        act.place(box, blk, (act.mapW - bw) / 2, 12, bw, 48);
        blk.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (act.liveMap == null || !act.liveMap.hasFix()) { act.tarjetas.fixGps(); return; }
            if ("internal".equals(act.prefs.getString("nav_app", null))) act.carbonoUi.openNavSearch(); else act.carbonoUi.openNavApp();
        }});
        blk.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("nav_app", "Navegación"); return true; } });
        int btnBg = Main.LIGHT ? 0xF2FFFFFF : 0xEB1B1C22;
        float bx = act.mapW - 30 - 40, by = act.mapH / 2 - 66;
        boolean zoom = act.mapH >= 220;
        if (!zoom) by = act.mapH / 2 - 20;
        FrameLayout loc = act.faroUi.faroIconBtn(Faro.I_LOCATE, 40, 19, btnBg);
        act.place(box, loc, bx, by, 40, 40);
        loc.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.autoZoom(); } });
        LinearLayout zc = new LinearLayout(act);
        zc.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable zd = act.round(btnBg, 12);
        if (Main.LIGHT) zd.setStroke(Math.max(1, (int) act.s), 0x14000000);
        zc.setBackground(zd);
        FrameLayout zin = act.faroUi.faroIconBtn(Faro.I_PLUS, 40, 18, 0), zout = act.faroUi.faroIconBtn(Faro.I_MINUS, 40, 18, 0);
        zc.addView(zin, new LinearLayout.LayoutParams((int) (40 * act.s), (int) (42 * act.s)));
        zc.addView(zout, new LinearLayout.LayoutParams((int) (40 * act.s), (int) (42 * act.s)));
        act.place(box, zc, bx, by + 48, 40, 84);
        zin.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.zoomBy(1); } });
        zout.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.zoomBy(-1); } });
        if (!zoom) zc.setVisibility(View.GONE);
        act.mapTagTv = act.tv("", 13, Main.TEXT, true);   // no se muestra: el estado del GPS va debajo de la ciudad
        act.navSearchBtn = null;
        act.mapTagBox = box;
    }

    /** Pestaña de abajo de la píldora: la hora, el clima y la fecha con el día. */
    void buildCockpitTab() {
        Cockpit.Tab tab = new Cockpit.Tab(act, act.s, Main.LIGHT, Main.RED);
        float tx = act.mapX + act.mapW / 2 - ckTabW / 2, ty = act.mapY + act.mapH - ckTabH * 0.62f;
        act.place(act.board, tab, tx, ty, ckTabW, ckTabH);
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER);
        float fs = ckTabW >= 270 ? 14 : 12;
        act.timeTv = act.tv("", fs, Main.TEXT, true);
        act.timeTv.setEllipsize(null);
        row.addView(act.timeTv);
        boolean wx = act.prefs.getBoolean("weather_on", true);
        if (wx) {
            row.addView(ckSep(), ckSepLp());
            act.ckWxIc = new Faro.Icon(act, Faro.I_CLOUD, Main.TEXT);
            row.addView(act.ckWxIc, new LinearLayout.LayoutParams((int) ((fs + 3) * act.s), (int) ((fs + 3) * act.s)));
            act.ckWxTv = act.tv("--°", fs, Main.TEXT, false);
            act.ckWxTv.setPadding((int) (5 * act.s), 0, 0, 0);
            act.ckWxTv.setEllipsize(null);
            row.addView(act.ckWxTv);
            View wxTap = row;   // tocar la pestaña abre el detalle del clima
            wxTap.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
        }
        row.addView(ckSep(), ckSepLp());
        act.dateTv = act.tv("", fs, Main.MUTED, false);
        act.dateTv.setEllipsize(null);
        row.addView(act.dateTv);
        act.place(tab, row, 0, 2, ckTabW, ckTabH - 2);
        act.ckClock = true;
    }

    View ckSep() {
        View v = new View(act);
        v.setBackgroundColor(Main.LIGHT ? 0x26000000 : 0x2EFFFFFF);
        return v;
    }

    LinearLayout.LayoutParams ckSepLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, (int) act.s), (int) (14 * act.s));
        lp.leftMargin = lp.rightMargin = (int) (10 * act.s);
        return lp;
    }

    void renderCockpitWx() {
        if (!(act.premium && Prem.cockpit())) return;
        Weather.Now n = act.weatherNow;
        if (act.ckWxTv != null) {
            act.ckWxTv.setText(n != null ? act.tarjetas.deg(n.temp) : "--°");
            act.ckWxIc.set(n != null ? Faro.weatherIcon(n.code, n.day) : Faro.I_CLOUD);
        }
        if (act.ckCityTv != null) act.ckCityTv.setText(n != null && n.city != null && n.city.length() > 0 ? n.city : I18n.t("Mapa"));
    }

    /**
     * Reproductor: la carátula redonda con el resplandor del acento a la izquierda; la canción y el artista, los minutos
     * con la línea de tiempo y abajo volumen −, anterior, reproducir (redondo, del color de acento), siguiente y
     * volumen +. El botón de arriba a la derecha abre la app de música (el puntito se enciende mientras suena).
     */
    void buildCockpitPlayer(float x, float y, float w, float hh) {
        FrameLayout card = act.faroUi.faroCard(x, y, w, hh);
        float p = 16;
        float d = Math.max(90, Math.min(hh - 2 * p + 12, w * 0.36f));
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        act.playerArt.setDisc(Main.LIGHT ? 0xFFE3E5E9 : 0xFF2A2B32, Main.RED);
        act.place(card, act.playerArt, p - 8, (hh - d) / 2, d, d);
        float tx = p - 8 + d + 8, tw = w - tx - p;
        // botón de la app de música (arriba a la derecha) con el puntito de «sonando»
        FrameLayout app = new FrameLayout(act);
        GradientDrawable ad = act.round(Cockpit.chip(Main.LIGHT), 10);
        if (Main.LIGHT) ad.setStroke(Math.max(1, (int) act.s), 0x12000000);
        app.setBackground(ad);
        ImageView ai = act.icon("music_note", 18);
        ai.setColorFilter(Main.TEXT);
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s));
        alp.gravity = Gravity.CENTER;
        app.addView(ai, alp);
        act.place(card, app, w - p - 34, p - 2, 34, 34);
        act.ckDot = new View(act);
        act.ckDot.setBackground(act.round(Main.RED, 4));
        act.place(card, act.ckDot, w - p - 34 + 26, p - 2 - 2, 9, 9);
        act.ckDot.setVisibility(View.INVISIBLE);
        app.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.openMusicApp(); } });
        app.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("music_app", "Música"); return true; } });
        float titH = 25 * Main.FONT, artH = 18 * Main.FONT, ctlH = 44;
        act.trackTv = act.tv("Nada sonando", 19, Main.TEXT, true);
        act.place(card, act.trackTv, tx, p, tw - 42, titH);
        act.artistTv = act.tv("Radio, Bluetooth o USB", 13, Main.MUTED, false);
        act.place(card, act.artistTv, tx, p + titH + 2, tw - 42, artH);
        act.sourceTv = act.tv("", 11, Main.SOFT, true);   // no se muestra (renderTrack lo llena)
        act.timePosTv = act.tv("", 11, Main.MUTED, false);   // no se muestra: los minutos van a los lados, arriba de la línea
        // los minutos arriba de la línea de tiempo (como la referencia)
        float ctlY = hh - p - ctlH + 4, lineY = ctlY - 12 - 10, minY = lineY - 16;
        float topFree = p + titH + 2 + artH + 4;
        if (minY < topFree) { minY = topFree; lineY = minY + 16; }
        act.cdPosTv = act.tv("", 11, Main.MUTED, false);
        act.place(card, act.cdPosTv, tx, minY, 60, 14);
        act.cdDurTv = act.tv("", 11, Main.MUTED, false);
        act.cdDurTv.setGravity(Gravity.RIGHT);
        act.place(card, act.cdDurTv, tx + tw - 60, minY, 60, 14);
        act.faroBar = new Faro.Timeline(act, act.s, Faro.track(Main.LIGHT), Main.TEXT);
        act.place(card, act.faroBar, tx - 4, lineY - 4, tw + 8, 18);
        // controles
        float cw = tw / 5f;
        for (int k = 0; k < 5; k++) {
            float cx = tx + cw * (k + 0.5f);
            if (k == 2) {
                FrameLayout play = new FrameLayout(act);
                play.setBackground(new Cockpit.PlayBg(Main.RED, Main.LIGHT));
                act.playIc = new ImageView(act);
                act.playIc.setImageBitmap(act.asset("ic/play_arrow.png"));
                act.playIc.setColorFilter(0xFFFFFFFF);
                FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int) (24 * act.s), (int) (24 * act.s));
                plp.gravity = Gravity.CENTER;
                play.addView(act.playIc, plp);
                act.place(card, play, cx - 26, ctlY - 4, 52, 52);
                play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
            } else if (k == 1 || k == 3) {
                FrameLayout b = act.faroUi.faroIconBtn(k == 1 ? Faro.I_PREV : Faro.I_NEXT, 44, 22, 0);
                act.place(card, b, cx - 22, ctlY, 44, 44);
                b.setOnClickListener(act.mediaClick(k == 1 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : KeyEvent.KEYCODE_MEDIA_NEXT));
            } else {
                final int dir = k == 0 ? -1 : 1;
                FrameLayout b = new FrameLayout(act);
                b.setBackground(act.round(Cockpit.chip(Main.LIGHT), 10));
                Cockpit.Vol vi = new Cockpit.Vol(act, Main.TEXT, dir > 0);
                FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s));
                vlp.gravity = Gravity.CENTER;
                b.addView(vi, vlp);
                act.place(card, b, cx - 18, ctlY + 4, 36, 36);
                b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.cardsUi.cardsVolume(dir); } });
            }
        }
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.openMusicApp(); } });
        card.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.showPlayerDiag(); return true; } });
        act.exportarBt.renderTrack();
    }

    void buildCockpitMaint(float x, float y, float w, float hh) {
        FrameLayout card = act.faroUi.faroCard(x, y, w, hh);
        act.ckMaintBox = card;
        ckMaintBoxW = w;
        ckMaintBoxH = hh;
        renderCockpitMaint();
    }

    float ckMaintBoxW, ckMaintBoxH;

    /** «● PRÓXIMOS MANTENIMIENTOS» y los tres más cercanos con lo que falta para cada uno a la derecha. */
    void renderCockpitMaint() {
        final FrameLayout card = act.ckMaintBox;
        if (card == null) return;
        card.removeAllViews();
        float w = ckMaintBoxW, hh = ckMaintBoxH, p = 16;
        LinearLayout chip = new LinearLayout(act);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(act.round(Cockpit.chip(Main.LIGHT), 14));
        chip.setPadding((int) (12 * act.s), 0, (int) (14 * act.s), 0);
        View dot = new View(act);
        dot.setBackground(act.round(Main.RED, 4));
        chip.addView(dot, new LinearLayout.LayoutParams((int) (8 * act.s), (int) (8 * act.s)));
        TextView ct = act.tv("", 12, Main.MUTED, false);
        ct.setText(I18n.t("Próximos mantenimientos").toUpperCase(I18n.loc));
        ct.setPadding((int) (8 * act.s), 0, 0, 0);
        chip.addView(ct);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, (int) (28 * act.s));
        clp.gravity = Gravity.TOP | Gravity.LEFT;
        clp.leftMargin = (int) (p * act.s);
        clp.topMargin = (int) (p * act.s);
        card.addView(chip, clp);
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(Main.C_MAINT); } });
        final List<org.json.JSONObject> l = act.mant.maint();
        List<double[]> items = new ArrayList<double[]>();   // {lo que falta, índice} (índice -1 = aceite)
        if (act.aceite.oilOn()) items.add(new double[]{(act.aceite.oilNextKm() - act.aceite.odoKm()) / Math.max(1, act.prefs.getFloat("oil_interval_km", 5000)), -1});
        for (int i = 0; i < l.size(); i++) items.add(new double[]{act.mant.taskFrac(l.get(i)), i});
        java.util.Collections.sort(items, new java.util.Comparator<double[]>() {
            public int compare(double[] a, double[] b) { return Double.compare(a[0], b[0]); }
        });
        float y0 = p + 28 + 8, area = hh - y0 - p + 4;
        if (items.isEmpty()) {
            TextView t1 = act.tv("Sin mantenimientos programados", 14, Main.TEXT, true);
            act.place(card, t1, p, y0 + area / 2 - 22 * Main.FONT, w - 2 * p, 20 * Main.FONT);
            TextView t2 = act.tv("Toca para agregar uno", 12, Main.RED, true);
            act.place(card, t2, p, y0 + area / 2 + 2, w - 2 * p, 16 * Main.FONT);
            return;
        }
        int rows = 3;
        float rowH = area / rows;
        float nameSize = Math.min(17, Math.max(13, rowH * 0.42f));
        for (int k = 0; k < Math.min(rows, items.size()); k++) {
            double f = items.get(k)[0];
            final int idx = (int) items.get(k)[1];
            String name, left;
            if (idx < 0) {
                float lk = act.aceite.oilNextKm() - act.aceite.odoKm();
                name = I18n.t("Cambio de aceite");
                left = Math.round(act.aceite.toUnit(lk)) <= 0 ? I18n.t("¡Ya toca!") : act.aceite.fmtDist(lk);
            } else {
                org.json.JSONObject o = l.get(idx);
                name = act.mant.taskName(o);
                left = f <= 0 ? I18n.t("¡Ya toca!") : act.mant.taskLeftText(o);
            }
            int uc = Faro.urgency(f, Main.LIGHT);
            FrameLayout row = new FrameLayout(act);
            act.place(card, row, p - 4, y0 + k * rowH, w - 2 * p + 8, rowH);
            View b = new View(act);
            b.setBackground(act.round(f < 0.15 ? uc : Main.TEXT, 3));
            act.place(row, b, 6, rowH / 2 - 3, 6, 6);
            float lw = Math.min(140, (w - 2 * p) * 0.42f);
            TextView nt = act.tv("", nameSize, Main.TEXT, false);
            nt.setText(name);
            nt.setGravity(Gravity.CENTER_VERTICAL);
            act.place(row, nt, 22, 0, w - 2 * p + 8 - 22 - lw - 8, rowH);
            TextView lt = act.tv("", 12, f < 0.15 ? uc : Main.MUTED, f < 0.15);
            lt.setText(left);
            lt.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            act.place(row, lt, w - 2 * p + 8 - lw - 6, 0, lw, rowH);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (idx < 0) act.aceite.oilMenu(); else act.mant.taskMenu(idx); } });
        }
    }
}
