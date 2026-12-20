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
final class TarjetasInicio {
    final Main act;

    TarjetasInicio(Main act) { this.act = act; }


    /**
     * Velocidad de ahora para la tarjeta de video y el regreso de «Explorar»: la del GPS (de hace menos de 5 s) o la
     * del escáner, la mayor. NaN si no hay ninguna (el video lo cuenta como en movimiento).
     */
    float currentKmh() {
        if (act.testKmhOn) return act.testKmh;
        long now = SystemClock.elapsedRealtime();
        float v = act.lastOk && now - act.lastFix < 5000 ? act.lastKmh : Float.NaN;
        if (Obd.SPEED.has() && now - Obd.SPEED.at < 5000) v = Float.isNaN(v) ? Obd.SPEED.value : Math.max(v, Obd.SPEED.value);
        return v;
    }
    ViewGroup videoHome;
    int videoHomeAt, videoBigMode;
    ViewGroup.LayoutParams videoHomeLp;

    void videoMode(VideoCard v, int mode) {
        if (act.videoBig != null) {                     // primero de vuelta a su tarjeta
            act.videoBig.removeView(v);
            ((ViewGroup) act.videoBig.getParent()).removeView(act.videoBig);
            act.videoBig = null;
            if (videoHome != null) videoHome.addView(v, Math.min(videoHomeAt, videoHome.getChildCount()), videoHomeLp);
            videoHome = null;
        }
        if (mode != 0 && v.getParent() instanceof ViewGroup) {
            videoHome = (ViewGroup) v.getParent();
            videoHomeAt = videoHome.indexOfChild(v);
            videoHomeLp = v.getLayoutParams();
            videoHome.removeView(v);
            act.videoBig = new FrameLayout(act);
            act.videoBig.setClickable(true);
            act.videoBig.addView(v, new FrameLayout.LayoutParams(-1, -1));
            if (mode == 2) {
                act.videoBig.setBackgroundColor(Color.BLACK);
                act.root.addView(act.videoBig, new FrameLayout.LayoutParams(-1, -1));
            } else {
                act.videoBig.setBackgroundColor(act.premium ? Prem.base(Main.LIGHT) : Main.BG);
                if (act.premium && Prem.cockpit()) {
                    act.place(act.board, act.videoBig, act.ckBodyX, act.ckBodyY, act.ckBodyW, act.ckBodyH);
                } else if (act.premium && Prem.cards()) {
                    act.place(act.board, act.videoBig, act.cdBodyX, act.cdBodyY, act.cdBodyW, act.cdBodyH);
                } else if (act.premium && Prem.carb()) {
                    // Carbono: tarjeta del vehículo + mapa (debajo de su barra de arriba y sin tapar la barra de apps)
                    act.place(act.board, act.videoBig, act.cbVX, act.cbVY, act.mapX + act.mapW - act.cbVX, act.mapY + act.mapH - act.cbVY);
                } else {
                    float top = 62, bottom = act.dockTop - (act.noDock ? 16 : 12);
                    act.place(act.board, act.videoBig, 12, top, act.auroraUi.premW() - 24, bottom - top);
                }
                if (Main.SDK >= 21) act.videoBig.setElevation(40 * act.s);   // encima de las tarjetas con sombra de los temas
            }
        }
        videoBigMode = act.videoBig != null ? mode : 0;
        v.setMode(videoBigMode);
    }

    void buildAaCard() {
        if (act.videoBig != null) { ((ViewGroup) act.videoBig.getParent()).removeView(act.videoBig); act.videoBig = null; videoHome = null; }
        if (act.videoCard != null) { act.videoCard.release(); act.videoCard = null; }
        act.centerPager = null;
        act.carbOvLive = null;
        LiveMapView.speedSrc = new LiveMapView.Speed() { public float kmh() { return currentKmh(); } };
        act.mapEmpty = null; act.mapEmptyTv = null;
        if (!act.showMap) {
            act.liveMap = null; act.navHud = null; act.navTurnIc = null; act.navDistTv = null; act.navStepTv = null;
            act.navEtaTv = null; act.navLaneBox = null; act.navLaneView = null; act.speedSignTv = null; act.camBadgeTv = null;
            act.mapTagBox = null; act.mapTagTv = null; act.navSearchBtn = null; act.aaBtnTv = null; act.aaSubTv = null;
            act.cpSubTv = null; act.mapGauge = null; act.mapGaugeBox = null; act.panelWx = null;
            seedLastLocation();
            return;
        }
        FrameLayout card = new FrameLayout(act);
        act.mapClipView = null;
        if (act.premium) {
            // Aurora: el mapa va dentro de un marco con su tamaño final; al entrar a «Solo mapa» la tarjeta sube
            // dentro del marco y el borde de abajo se queda quieto (no se asoma por debajo junto a la barra)
            FrameLayout clip = new Faro.Clip(act);
            act.place(act.board, clip, act.mapX, act.mapY, act.mapW, act.mapH);
            act.place(clip, card, 0, 0, act.mapW, act.mapH);
            act.mapClipView = clip;
        } else act.place(act.board, card, act.mapX, act.mapY, act.mapW, act.mapH);
        act.mapCardView = card;
        // 2.35 «Mapa y video»: la tarjeta es un carrusel. La página del mapa lleva todo lo de siempre (botones, clima,
        // navegación); la del video, solo el video (sin el mapa de adorno: alrededor se ve el fondo del tema).
        // Mirage Glass: la ventana muestra el mapa o el celular (sin el carrusel de video)
        final boolean carousel = !(act.premium && Prem.mirage()) && "both".equals(act.prefs.getString("center_card", "map"));
        // Sport Cockpit: siempre con el carrusel (aunque sea de una página) para deslizar entre Cabina y Mapa
        final boolean ckPager = act.premium && Prem.cockpit();
        if (carousel || ckPager) {
            final FrameLayout outer = card;
            act.centerPager = new CenterPager(act, act.s);
            outer.addView(act.centerPager, new FrameLayout.LayoutParams(-1, -1));
            card = new FrameLayout(act);
            act.centerPager.addPage(card);
            if (carousel) {
            FrameLayout vp = new FrameLayout(act);
            act.videoCard = new VideoCard(act, act.s, act.prefs, new VideoCard.Speed() { public float kmh() { return currentKmh(); } },
                new VideoCard.Host() {
                    public void videoMode(VideoCard v, int mode) { TarjetasInicio.this.videoMode(v, mode); }
                    public void pickVideo(VideoCard v) { act.personalizar.pickVideo(v); }
                    public void confirmMoving(VideoCard v) { act.personalizar.confirmVideoMoving(v); }
                });
            vp.addView(act.videoCard, new FrameLayout.LayoutParams(-1, -1));
            act.centerPager.addPage(vp);
            }
        }
        // fondo decorativo mientras no hay GPS; encima, el mapa en vivo (Faro: sin dibujo de relleno, el área queda limpia)
        if (!(act.premium && Prem.faroFam())) card.addView(new MapView(act, act.s, 20 * act.s), new FrameLayout.LayoutParams(-1, -1));
        if (!act.prefs.getBoolean("map_live", true)) { act.liveMap = null; seedLastLocation(); buildAaCardRest(card); startCenterPager(); return; }
        act.liveMap = new LiveMapView(act, act.s, 20 * act.s);
        card.addView(act.liveMap, new FrameLayout.LayoutParams(-1, -1));
        // Aurora: esquinas redondas de verdad sobre el fondo y el mapa un poco translúcido
        // (Mirage Glass: el mapa va nítido dentro del vidrio; sus esquinas las tapa Mirage.Corners)
        if (act.premium && act.premBg != null && !Prem.mirage()) act.liveMap.setBackdrop(act.premBg, act.premBgHolder, Prem.mapAlpha(Main.MAP_LIGHT));
        if (act.premium && Prem.faroFam()) { act.liveMap.setAttribution(14 * act.s, (Prem.cards() ? 82 : 70) * act.s); act.liveMap.setTone(Faro.mapTone(Main.MAP_LIGHT)); }
        // Cobalto: el mapa se difumina hasta donde empieza el reproductor (abajo, hacia las tarjetas, en vertical)
        if (act.premium && Prem.cob() && !act.mapOnly && act.premBg != null) act.liveMap.setFade(act.vertical ? 2 : 1, (act.vertical ? 150 : Math.max(260, act.mapW * 0.5f)) * act.s);
        act.liveMap.setVisibility(act.premium && Prem.faroFam() ? View.VISIBLE : View.INVISIBLE);
        // Faro, Carbono y tarjetas no tienen el mapa de muestra: sin posición, en el centro el ícono de ubicación y
        // el estado del GPS (como el círculo de Sport Cockpit); updateMapTag lo quita al llegar la posición
        if (act.premium && Prem.faroFam() && !Prem.cockpit()) {
            act.mapEmpty = new LinearLayout(act);
            act.mapEmpty.setOrientation(LinearLayout.VERTICAL);
            act.mapEmpty.setGravity(Gravity.CENTER);
            float ei = Math.max(28, Math.min(56, Math.min(act.mapW, act.mapH) * 0.12f));
            Faro.Icon eic = new Faro.Icon(act, Faro.I_LOCATE, Main.RED);
            eic.setStroke(1.6f);
            act.mapEmpty.addView(eic, new LinearLayout.LayoutParams((int) (ei * act.s), (int) (ei * act.s)));
            act.mapEmptyTv = act.tv("Buscando GPS…", Math.max(13, Math.min(18, ei * 0.36f)), Main.MUTED, false);
            act.mapEmptyTv.setGravity(Gravity.CENTER);
            act.mapEmptyTv.setSingleLine(false);
            act.mapEmptyTv.setMaxLines(2);
            act.mapEmptyTv.setPadding(0, (int) (ei * 0.25f * act.s), 0, 0);
            act.mapEmpty.addView(act.mapEmptyTv, new LinearLayout.LayoutParams(-2, -2));
            FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams((int) (Math.min(act.mapW * 0.8f, 320) * act.s), -2);
            elp.gravity = Gravity.CENTER;
            card.addView(act.mapEmpty, elp);
        }
        // 2.35: tocar el mapa entra a «Explorar» (antes cambiaba el zoom); mantener presionado: con la navegación
        // integrada, «Navegar hasta aquí» al punto tocado (también explorando); si no, el diagnóstico de siempre
        act.liveMap.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                double[] p = "internal".equals(act.prefs.getString("nav_app", null)) && act.liveMap != null ? act.liveMap.pressedLatLon() : null;
                if (p != null) askNavHere(p[0], p[1]);
                else showMapDiag();
                return true;
            }
        });
        act.liveMap.setOwnButtons(act.premium && Prem.faroFam());   // Faro y Carbono ya tienen + − y centrar
        act.liveMap.setDragExplores(!carousel && !ckPager);
        act.liveMap.exploreListener = new LiveMapView.Listener() { public void onExplore(boolean on) { applyCenterOverlays(); } };
        seedLastLocation();

        buildAaCardRest(card);
        startCenterPager();
    }

    /** Deja el carrusel en la página de la última vez (el video solo se activa si se ve). */
    void startCenterPager() {
        if (act.centerPager == null) return;
        act.centerPager.setListener(new CenterPager.Listener() { public void onPage(int p) {
            act.prefs.edit().putInt("center_page", p).apply();
            if (act.videoCard != null && act.videoBig == null) act.videoCard.setActive(p == 1);
            if (p == 1 && act.liveMap != null) act.liveMap.follow();
            applyCenterOverlays();
            act.cockpitUi.ckOnPage(p);
        }});
        act.centerPager.setPage(act.prefs.getInt("center_page", 0));
    }

    /** Carbono: el reproductor y el clima flotantes se esconden en la página del video y mientras se explora el mapa. */
    void applyCenterOverlays() {
        if (act.cdPlayerOuter != null) {
            // Premium Cards: en la página del video el reproductor se aparta (vuelve como estaba en la del mapa)
            boolean want = !(act.centerPager != null && act.centerPager.page() == 1) && act.prefs.getBoolean("cards_player_open", true);
            if (want != act.cdPlayerOpen) act.cardsUi.setCardsPlayer(want, true);
        }
        final FrameLayout ov = act.carbOvLive;
        if (ov == null) return;
        boolean hide = (act.centerPager != null && act.centerPager.page() == 1) || (act.liveMap != null && act.liveMap.isExploring());
        ov.animate().cancel();
        if (hide) {
            if (ov.getVisibility() != View.VISIBLE) return;
            ov.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() { public void run() { ov.setVisibility(View.INVISIBLE); } });
        } else {
            if (ov.getVisibility() == View.VISIBLE && ov.getAlpha() == 1f) return;
            ov.setVisibility(View.VISIBLE);
            ov.animate().alpha(1f).setDuration(200);
        }
    }

    /** Mientras se arma la tarjeta: lo que el velocímetro chico ocupa a la derecha (para los botones de «Explorar»). */
    float ctlTopEdge, ctlBottomEdge = 9999;

    void buildAaCardRest(FrameLayout card) {
        final boolean faroT = act.premium && Prem.faroFam();
        if (faroT && Prem.cockpit()) act.cockpitUi.buildCockpitMapTop(card);
        else if (faroT && Prem.cards()) act.cardsUi.buildCardsMapTop(card);
        else if (faroT) act.faroUi.buildFaroMapTop(card);
        else {
        LinearLayout topRow = new LinearLayout(act);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tag = new LinearLayout(act);
        tag.setGravity(Gravity.CENTER_VERTICAL);
        tag.setBackground(act.round((Main.CARD & 0x00FFFFFF) | 0xE0000000, 12));
        tag.setPadding((int) (12 * act.s), (int) (7 * act.s), (int) (12 * act.s), (int) (7 * act.s));
        tag.addView(act.icon("my_location", 16), new LinearLayout.LayoutParams((int) (16 * act.s), (int) (16 * act.s)));
        act.mapTagTv = act.tv("Buscando GPS…", 13, Main.TEXT, true);
        act.mapTagTv.setPadding((int) (8 * act.s), 0, 0, 0);
        tag.addView(act.mapTagTv);
        topRow.addView(tag);
        tag.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { fixGps(); }
        });

        LinearLayout goBtn = new LinearLayout(act);
        goBtn.setGravity(Gravity.CENTER_VERTICAL);
        goBtn.setBackground(act.round((Main.CARD & 0x00FFFFFF) | 0xE0000000, 12));
        goBtn.setPadding((int) (10 * act.s), (int) (7 * act.s), (int) (12 * act.s), (int) (7 * act.s));
        ImageView goIc = act.icon("navigation", 16);
        goIc.setColorFilter(Main.RED);
        goBtn.addView(goIc, new LinearLayout.LayoutParams((int) (16 * act.s), (int) (16 * act.s)));
        TextView goTv = act.tv("Ir a…", 13, Main.TEXT, true);
        goTv.setPadding((int) (6 * act.s), 0, 0, 0);
        goBtn.addView(goTv);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, -2);
        glp.leftMargin = (int) (8 * act.s);
        topRow.addView(goBtn, glp);
        goBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.carbonoUi.openNavSearch(); }
        });
        if (!act.prefs.getBoolean("map_live", true) || !"internal".equals(act.prefs.getString("nav_app", null))) goBtn.setVisibility(View.GONE);
        act.navSearchBtn = goBtn;
        act.mapTagBox = topRow;
        // Mirage Glass: la ventana es angosta; arriba solo «Ir a…» (con la navegación integrada) y sin la etiqueta del GPS
        if (act.premium && Prem.mirage()) { tag.setVisibility(View.GONE); ((LinearLayout.LayoutParams) goBtn.getLayoutParams()).leftMargin = 0; }
        act.placeWrap(card, topRow, act.premium && Prem.mirage() ? 10 : 16, act.premium && Prem.mirage() ? 10 : 16);
        }

        LinearLayout hud = new LinearLayout(act);
        hud.setOrientation(LinearLayout.HORIZONTAL);
        hud.setGravity(Gravity.CENTER_VERTICAL);
        hud.setBackground(act.round((Main.CARD & 0x00FFFFFF) | 0xEB000000, 16));
        hud.setPadding((int) (10 * act.s), (int) (8 * act.s), (int) (10 * act.s), (int) (8 * act.s));
        FrameLayout turnBox = new FrameLayout(act);
        turnBox.setBackground(act.round(Main.RED, 12));
        act.navTurnIc = new Nav.ManeuverView(act);
        turnBox.addView(act.navTurnIc, new FrameLayout.LayoutParams(-1, -1));
        hud.addView(turnBox, new LinearLayout.LayoutParams((int) (48 * act.s), (int) (48 * act.s)));
        LinearLayout hudMid = new LinearLayout(act);
        hudMid.setOrientation(LinearLayout.VERTICAL);
        hudMid.setPadding((int) (12 * act.s), 0, (int) (8 * act.s), 0);
        LinearLayout hudTop = new LinearLayout(act);
        hudTop.setGravity(Gravity.CENTER_VERTICAL);
        act.navDistTv = act.tv("", 19, Main.TEXT, true);
        hudTop.addView(act.navDistTv, new LinearLayout.LayoutParams(0, -2, 1));
        act.navEtaTv = act.tv("", 12, Main.MUTED, false);
        act.navEtaTv.setGravity(Gravity.RIGHT);
        act.navEtaTv.setPadding((int) (8 * act.s), (int) (2 * act.s), (int) (4 * act.s), (int) (2 * act.s));
        act.navEtaTv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean clock = !act.prefs.getBoolean("nav_eta_clock", false);
                act.prefs.edit().putBoolean("nav_eta_clock", clock).apply();
                updateNavHud();
                act.toast(clock ? "Mostrando hora de llegada" : "Mostrando tiempo restante");
            }
        });
        hudTop.addView(act.navEtaTv);
        hudMid.addView(hudTop);
        act.navStepTv = act.tv("", 13, Main.SOFT, false);
        act.navStepTv.setSingleLine(false);
        act.navStepTv.setMaxLines(2);
        act.navStepTv.setPadding(0, (int) (2 * act.s), 0, 0);
        hudMid.addView(act.navStepTv);
        hud.addView(hudMid, new LinearLayout.LayoutParams(0, -2, 1));
        TextView stopBtn = act.tv("✕", 14, Main.TEXT, true);
        stopBtn.setGravity(Gravity.CENTER);
        stopBtn.setBackground(act.round(Main.BTN, 17));
        hud.addView(stopBtn, new LinearLayout.LayoutParams((int) (34 * act.s), (int) (34 * act.s)));
        stopBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.carbonoUi.stopInternalNav(); }
        });
        hud.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.carbonoUi.openNavMenu(); }
        });
        act.navHud = hud;
        act.place(card, hud, 12, 12, act.mapW - 24, 72);

        // 2.18: qué botones de conexión se ven (Reinaldo, MIGSGx #12). Con uno o ninguno, el clima usa el espacio libre.
        String cm = act.prefs.getString("conn_buttons", "both");
        // Carbono: Android Auto y CarPlay van en la barra de arriba (el reproductor y el clima flotan abajo del mapa)
        boolean carbT = act.premium && (Prem.carb() || Prem.cards() || Prem.cockpit() || Prem.mirage());
        boolean showAa = !carbT && ("both".equals(cm) || "aa".equals(cm)), showCp = !carbT && ("both".equals(cm) || "cp".equals(cm));
        int nBtn = (showAa ? 1 : 0) + (showCp ? 1 : 0);
        // Aurora con su cabecera: el clima ya tiene su tarjeta arriba (con «Solo mapa» vuelve al panel)
        boolean wx = nBtn < 2 && act.prefs.getBoolean("weather_on", true) && !(act.premium && !act.mapOnly);
        boolean hasPanel = nBtn > 0 || wx;
        final float panelY = hasPanel ? act.mapH - 96 : act.mapH, panelW = act.mapW - 24 - act.insL - act.insR;
        final FrameLayout panel = new FrameLayout(act);
        panel.setBackground(act.round(faroT ? Faro.glass(Main.LIGHT) : (Main.CARD & 0x00FFFFFF) | 0xEB000000, 16));
        act.place(card, panel, 12 + act.insL, panelY, panelW, 84);
        if (!hasPanel) panel.setVisibility(View.GONE);

        // botón redondo del navegador: tamaño, lado u oculto (Tinoyevski #18, Andrés). Normal = el de siempre.
        int nbSize = act.prefs.getInt("nav_btn_size", 0);   // 0 normal, 1 grande, 2 muy grande, 3 oculto
        float nb = nbSize == 1 ? 68 : nbSize == 2 ? 84 : 52;
        String nbSide = act.prefs.getString("nav_btn_side", "auto");
        boolean nbLeft = "left".equals(nbSide) || ("auto".equals(nbSide) && act.playerLeft);
        final View navBtn = act.circleIcon("map", nb, nb / 2, (Main.CARD & 0x00FFFFFF) | 0xEB000000);
        act.place(card, navBtn, nbLeft ? 12 + act.insL : act.mapW - 12 - nb - act.insR, panelY - 12 - nb, nb, nb);
        if (nbSize == 3 || faroT || (act.premium && Prem.mirage())) navBtn.setVisibility(View.GONE);   // Faro: el buscador de arriba abre la navegación
        // 2.20 (Daniel): mini velocímetro sobre el mapa cuando la tarjeta del vehículo está oculta
        act.mapGauge = null;
        ctlTopEdge = 0; ctlBottomEdge = 9999;
        boolean gaugeTopLeft = false;
        // Aurora con «Solo mapa»: velocímetro mixto abajo a la izquierda (horizontal y vertical)
        final boolean premGauge = act.premium && act.mapOnly && act.carSpeed;
        if (premGauge || (!act.premium && !act.showCar && act.carSpeed && act.prefs.getBoolean("map_gauge", false))) {
            FrameLayout gb = new FrameLayout(act);
            act.mapGauge = new Gauge(act, act.s);
            act.mapGauge.setColors(Main.RED, Main.TEXT, Main.SOFT);
            act.mapGauge.setUnit(useMph());
            act.mapGauge.setSmall(true);
            if (premGauge) act.mapGauge.setNumber(true);
            gb.addView(act.mapGauge, new FrameLayout.LayoutParams(-1, -1));
            // tamaño (pequeño/normal/grande) limitado para que en pantallas bajas no tape el mapa
            int gsz = premGauge ? 1 : act.prefs.getInt("map_gauge_size", 1);
            float gs = gsz == 0 ? 108 : gsz == 2 ? 160 : 132;
            gs = Math.min(gs, Math.min(act.mapH * 0.45f, act.mapW * 0.42f));
            // sin círculo de fondo (2.34, Andrés): el velocímetro y las revoluciones van directo sobre el mapa
            gb.setBackground(null);
            if (premGauge) gb.setBackground(act.round(Main.LIGHT ? 0xD9FFFFFF : 0xD91B1724, gs / 2));
            // esquina: automático = arriba, en el lado contrario al botón del navegador (como antes)
            String corner = premGauge ? "bl" : act.prefs.getString("map_gauge_corner", "auto");
            if ("auto".equals(corner)) corner = nbLeft ? "tr" : "tl";
            boolean gLeft = corner.endsWith("l"), gBottom = corner.startsWith("b");
            gaugeTopLeft = gLeft && !gBottom;
            float gx = gLeft ? 12 : act.mapW - 12 - gs, gy = 52;
            if (gBottom) gx = gLeft ? 12 + act.insL : act.mapW - 12 - gs - act.insR;
            if (gBottom) {
                gy = Math.max(52, panelY - 12 - gs);
                // abajo del mismo lado que el botón del navegador: se corre hacia adentro para no taparlo
                if (nbSize != 3 && gLeft == nbLeft) gx = gLeft ? 12 + act.insL + nb + 12 : act.mapW - 12 - gs - act.insR - nb - 12;
                act.mapGaugeBox = gb;
            } else act.mapGaugeBox = null;
            act.place(card, gb, gx, gy, gs, gs);
            if (!gLeft) { if (gBottom) ctlBottomEdge = Math.min(ctlBottomEdge, gy); else ctlTopEdge = Math.max(ctlTopEdge, gy + gs); }
        } else act.mapGaugeBox = null;
        // 2.35: los botones de «Explorar» (a la derecha) quedan entre lo de arriba y lo de abajo de este tema
        if (act.liveMap != null && !faroT) {
            float cb = Math.min(hasPanel ? panelY - 28 : act.mapH, ctlBottomEdge);
            boolean nbShown = nbSize != 3;
            act.liveMap.setControlsInset(Math.max(56, ctlTopEdge) * act.s, (act.mapH - cb) * act.s, !nbShown ? 0 : nbLeft ? -1 : 1,
                    nbShown ? (panelY - 12 - nb) * act.s : -1, (nb + 12) * act.s);
        }
        ctlTopEdge = 0; ctlBottomEdge = 9999;

        FrameLayout laneBox = new FrameLayout(act);
        laneBox.setBackground(act.round((Main.CARD & 0x00FFFFFF) | 0xEB000000, 10));
        laneBox.setPadding((int) (6 * act.s), (int) (4 * act.s), (int) (6 * act.s), (int) (4 * act.s));
        act.navLaneView = new Nav.LaneStripView(act);
        act.navLaneView.setColors(Main.TEXT, (Main.MUTED & 0x00FFFFFF) | 0x66000000, Main.BTN);
        laneBox.addView(act.navLaneView, new FrameLayout.LayoutParams(-1, -1));
        laneBox.setVisibility(View.GONE);
        act.navLaneBox = laneBox;
        float laneW = Math.min(184, Math.max(110, act.mapW - 140));
        act.place(card, laneBox, (act.mapW - laneW) * 0.5f, 92, laneW, 30);

        act.speedSignTv = act.tv("", 15, 0xFF181A1F, true);
        act.speedSignTv.setGravity(Gravity.CENTER);
        act.speedSignTv.setVisibility(View.GONE);
        float sdx = gaugeTopLeft ? act.mapW - 58 : 12;
        act.place(card, act.speedSignTv, sdx, 92, 46, 46);
        if (faroT) act.speedSignTv = null;   // Faro: el límite va en el velocímetro

        act.camBadgeTv = act.tv("", 11, Color.WHITE, true);
        act.camBadgeTv.setBackground(act.round(0xFFD92B2B, 10));
        act.camBadgeTv.setPadding((int) (8 * act.s), (int) (3 * act.s), (int) (8 * act.s), (int) (3 * act.s));
        act.camBadgeTv.setVisibility(View.GONE);
        act.placeWrap(card, act.camBadgeTv, gaugeTopLeft ? Math.max(12, act.mapW - 108) : 12, 144);

        updateNavHud();
        navBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.carbonoUi.openNavApp(); }
        });
        navBtn.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { act.inicioPred.pickFor("nav_app", "Navegación"); return true; }
        });

        float slotW = (panelW - 28) / 2, fullW = panelW - 20;
        View aa = null, cp = null;
        if (!carbT) { act.aaBtnTv = null; act.aaSubTv = null; act.cpSubTv = null; }
        float x = 10;
        if (showAa) {
            aa = projButton("navigation", "Android Auto", faroT ? Faro.tile(Main.LIGHT) : Main.RED, !faroT);
            if (faroT) act.faroUi.faroProj(aa, true);
            act.aaBtnTv = (TextView) aa.getTag();
            float w = nBtn == 2 || wx ? slotW : fullW;
            act.place(panel, aa, x, 10, w, 64);
            x += w + 8;
        }
        if (showCp) {
            cp = projButton("phone_iphone", "CarPlay", faroT ? Faro.tile(Main.LIGHT) : Main.BTN, false);
            if (faroT) act.faroUi.faroProj(cp, false);
            act.cpSubTv = (TextView) cp.getTag();
            float w = nBtn == 2 || wx ? slotW : fullW;
            act.place(panel, cp, x, 10, w, 64);
            x += w + 8;
        }
        if (!carbT) act.aaSubTv = act.aaBtnTv;
        act.panelWx = null;
        if (wx) buildPanelWeather(panel, x, nBtn == 0 ? fullW : slotW, nBtn == 0);

        // Android Auto / CarPlay plegables: una flechita los esconde para ver todo el mapa (Druids07, idea de Andrés).
        // Tocar o deslizar la flechita hacia arriba los muestra; hacia abajo (o deslizar los botones) los esconde.
        final FrameLayout handle = new FrameLayout(act);
        handle.setBackground(act.round(faroT ? Faro.glass(Main.LIGHT) : (Main.CARD & 0x00FFFFFF) | 0xEB000000, 11));
        final ImageView chev = act.icon("chevron_right", 18);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s));
        clp.gravity = Gravity.CENTER;
        handle.addView(chev, clp);
        act.place(card, handle, 12 + act.insL + (panelW - 64) / 2, panelY - 28, 64, 24);
        final float shift = 96 * act.s;
        final View[] moving = act.mapGaugeBox != null ? new View[]{panel, navBtn, handle, act.mapGaugeBox} : new View[]{panel, navBtn, handle};
        if (!hasPanel) handle.setVisibility(View.GONE);
        final boolean open0 = act.prefs.getBoolean("aa_panel_open", true);
        for (View v : moving) v.setTranslationY(open0 ? 0 : shift);
        chev.setRotation(open0 ? 90 : -90);
        // #68: lo que tapan abajo el panel y su flechita (abierto / plegado), para el carro «Abajo»
        final float coverOpen = hasPanel ? (act.mapH - panelY + 28) * act.s : 0, coverShut = hasPanel ? 28 * act.s : 0;
        if (act.liveMap != null) act.liveMap.setBottomCover(open0 ? coverOpen : coverShut);
        final Runnable[] setOpen = new Runnable[2];   // [0] mostrar, [1] esconder
        for (int k = 0; k < 2; k++) {
            final boolean show = k == 0;
            setOpen[k] = new Runnable() { public void run() {
                act.prefs.edit().putBoolean("aa_panel_open", show).apply();
                for (View v : moving) v.animate().translationY(show ? 0 : shift).setDuration(220);
                chev.animate().rotation(show ? 90 : -90).setDuration(220);
                if (act.liveMap != null) act.liveMap.setBottomCover(show ? coverOpen : coverShut);
            }};
        }
        handle.setOnTouchListener(new View.OnTouchListener() {
            float y0;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); return true; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
                float d = e.getRawY() - y0;
                boolean isOpen = act.prefs.getBoolean("aa_panel_open", true);
                if (d < -12 * act.s) setOpen[0].run();
                else if (d > 12 * act.s) setOpen[1].run();
                else setOpen[isOpen ? 1 : 0].run();
                return true;
            }
        });
        View.OnTouchListener swipeDown = new View.OnTouchListener() {
            float x0, y0;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getRawX(); y0 = e.getRawY(); return false; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return false;
                float dx = e.getRawX() - x0, d = e.getRawY() - y0;
                if (d < 30 * act.s || d < 2 * Math.abs(dx)) return false;
                MotionEvent c = MotionEvent.obtain(e);
                c.setAction(MotionEvent.ACTION_CANCEL);
                v.onTouchEvent(c);   // que no abra Android Auto/CarPlay
                c.recycle();
                setOpen[1].run();
                return true;
            }
        };
        if (act.panelWx != null) act.panelWx.setOnTouchListener(swipeDown);
        if (aa != null) {
            aa.setOnTouchListener(swipeDown);
            aa.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { act.inicioPred.openAndroidAuto(); }
            });
            aa.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { act.inicioPred.chooseConnection(null); return true; }
            });
        }
        if (cp != null) {
            cp.setOnTouchListener(swipeDown);
            cp.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { act.openCarPlay(); }
            });
            cp.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { act.inicioPred.pickFor("carplay", "CarPlay"); return true; }
            });
        }
        updateMapTag();
    }

    /**
     * Clima en el panel del mapa (2.18, Reinaldo): ícono, temperatura, estado y máx/mín. A todo el ancho (sin botones
     * de conexión) también muestra las próximas horas. Tocarlo abre el detalle.
     */
    void buildPanelWeather(FrameLayout panel, float x, float w, boolean wide) {
        LinearLayout b = new LinearLayout(act);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(act.round(Main.BTN, 14));
        b.setPadding((int) (12 * act.s), 0, (int) (10 * act.s), 0);
        act.panelWxIc = act.icon("cloud", 30);
        b.addView(act.panelWxIc, new LinearLayout.LayoutParams((int) (30 * act.s), (int) (30 * act.s)));
        act.panelWxTemp = act.tv("--°", 22, Main.TEXT, true);
        act.panelWxTemp.setPadding((int) (8 * act.s), 0, (int) (8 * act.s), 0);
        b.addView(act.panelWxTemp);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        act.panelWxDesc = act.tv("Clima", 13, Main.TEXT, true);
        act.panelWxHiLo = act.tv("", 11, Main.MUTED, false);
        act.panelWxHiLo.setPadding(0, (int) (3 * act.s), 0, 0);
        col.addView(act.panelWxDesc);
        col.addView(act.panelWxHiLo);
        b.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        act.panelWxHours = null;
        if (wide) {
            act.panelWxHours = new LinearLayout(act);
            act.panelWxHours.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            b.addView(act.panelWxHours, new LinearLayout.LayoutParams(-2, -1));
        }
        act.place(panel, b, x, 10, w, 64);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showWeatherDetail(); } });
        act.panelWx = b;
        showPanelWeather();
    }

    String deg(double t) { return I18n.integer(Math.round(t)) + "°"; }

    String hourLabel(int hh) {
        String fmt = act.prefs.getString("clock", "auto");
        boolean h24 = "24".equals(fmt) || ("auto".equals(fmt) && android.text.format.DateFormat.is24HourFormat(act));
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hh);
        c.set(Calendar.MINUTE, 0);
        return I18n.sdf(h24 ? "HH:mm" : "h a").format(c.getTime());
    }

    void showPanelWeather() {
        act.faroUi.renderFaroWx();
        act.cardsUi.renderCardsWx();
        act.cockpitUi.renderCockpitWx();
        act.mirageUi.renderMirageWx();
        if (act.panelWx == null) return;
        Weather.Now n = act.weatherNow;
        if (n == null) {
            act.panelWxIc.setImageBitmap(act.asset("ic/cloud.png"));
            act.panelWxTemp.setText("--°");
            act.panelWxDesc.setText(I18n.t("Clima"));
            act.panelWxHiLo.setText(I18n.t(Double.isNaN(act.wLat) ? "Esperando la ubicación…" : "Cargando…"));
            if (act.panelWxHours != null) act.panelWxHours.removeAllViews();
            return;
        }
        act.panelWxIc.setImageBitmap(act.asset("ic/" + Weather.icon(n.code, n.day) + ".png"));
        act.panelWxTemp.setText(deg(n.temp));
        act.panelWxDesc.setText(I18n.t(Weather.describe(n.code)));
        Weather.Day d = n.today();
        String hl = d != null ? I18n.t("Máx " + deg(d.hi) + " · Mín " + deg(d.lo)) : (n.city != null ? n.city : "");
        act.panelWxHiLo.setText(hl);
        if (act.panelWxHours != null) {
            act.panelWxHours.removeAllViews();
            for (int i = 1; i < n.hours.size() && i <= 3; i++) {
                Weather.Hour hr = n.hours.get(i);
                LinearLayout c = new LinearLayout(act);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setGravity(Gravity.CENTER_HORIZONTAL);
                c.addView(act.tv(hourLabel(hr.hour), 10, Main.MUTED, false));
                ImageView ic = act.icon(Weather.icon(hr.code, hr.day), 16);
                c.addView(ic, new LinearLayout.LayoutParams((int) (16 * act.s), (int) (16 * act.s)));
                c.addView(act.tv(deg(hr.temp), 12, Main.TEXT, true));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (52 * act.s), -2);
                act.panelWxHours.addView(c, lp);
            }
        }
    }

    /** Probabilidad de lluvia con el ícono del paraguas (vacío si no va a llover). */
    View rainView(int pct, float size, int gravity) {
        LinearLayout l = new LinearLayout(act);
        l.setGravity(gravity);
        if (pct > 0) {
            ImageView u = act.icon("umbrella", size);
            u.setAlpha(0.6f);
            l.addView(u, new LinearLayout.LayoutParams((int) (size * act.s), (int) (size * act.s)));
            TextView t = act.tv(I18n.integer(pct) + "%", size, Main.MUTED, false);
            t.setPadding((int) (3 * act.s), 0, 0, 0);
            l.addView(t);
        } else l.addView(act.tv(" ", size, Main.MUTED, false));
        return l;
    }

    /** Detalle del clima: ahora, próximas horas y los próximos días (tocando el clima de arriba o el del panel). */
    /** Humedad, viento, presión, UV, sol… en dos columnas; solo lo que mandó el servicio del clima. */
    private void addWeatherDetails(LinearLayout box, Weather.Now n) {
        java.util.List<String[]> rows = new java.util.ArrayList<String[]>();
        boolean imp = "mph".equals(n.windUnit);
        if (n.humidity >= 0) rows.add(new String[]{"Humedad", I18n.integer(n.humidity) + "%"});
        if (!Double.isNaN(n.feels)) rows.add(new String[]{"Sensación térmica", deg(n.feels)});
        if (!Double.isNaN(n.wind)) rows.add(new String[]{"Viento", I18n.integer(Math.round(n.wind)) + " " + n.windUnit
            + (n.windDir >= 0 ? " " + I18n.t("del") + " " + Weather.windFrom(n.windDir) : "")});
        if (!Double.isNaN(n.gusts)) rows.add(new String[]{"Ráfagas", I18n.integer(Math.round(n.gusts)) + " " + n.windUnit});
        if (!Double.isNaN(n.dew)) rows.add(new String[]{"Punto de rocío", deg(n.dew)});
        if (n.clouds >= 0) rows.add(new String[]{"Nubosidad", I18n.integer(n.clouds) + "%"});
        if (!Double.isNaN(n.precip)) rows.add(new String[]{"Lluvia ahora", String.format(I18n.loc, "%.1f mm", n.precip)});
        if (!Double.isNaN(n.pressure)) rows.add(new String[]{"Presión", I18n.integer(Math.round(n.pressure)) + " hPa"});
        if (!Double.isNaN(n.visibility)) {
            double v = imp ? n.visibility / 1609.34 : n.visibility / 1000.0;
            rows.add(new String[]{"Visibilidad", (v >= 10 ? I18n.integer(Math.round(v)) : String.format(I18n.loc, "%.1f", v)) + (imp ? " mi" : " km")});
        }
        Weather.Day d0 = n.today();
        if (!Double.isNaN(n.uv)) rows.add(new String[]{"Índice UV", String.format(I18n.loc, "%.0f", n.uv) + " · " + I18n.t(Weather.uvLevel(n.uv))});
        if (d0 != null && !Double.isNaN(d0.uvMax)) rows.add(new String[]{"UV máximo hoy", String.format(I18n.loc, "%.0f", d0.uvMax) + " · " + I18n.t(Weather.uvLevel(d0.uvMax))});
        if (d0 != null && d0.sunrise != null) rows.add(new String[]{"Salida del sol", clockOf(d0.sunrise)});
        if (d0 != null && d0.sunset != null) rows.add(new String[]{"Puesta del sol", clockOf(d0.sunset)});
        if (rows.isEmpty()) return;
        TextView dt = act.tv("DETALLES", 11, Main.MUTED, true);
        dt.setPadding(0, (int) (16 * act.s), 0, (int) (6 * act.s));
        box.addView(dt);
        LinearLayout line = null;
        for (int i = 0; i < rows.size(); i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(act);
                box.addView(line);
            }
            LinearLayout cell = new LinearLayout(act);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setPadding(0, (int) (4 * act.s), (int) (12 * act.s), (int) (4 * act.s));
            cell.addView(act.tv(rows.get(i)[0], 12, Main.MUTED, false));
            cell.addView(act.tv(rows.get(i)[1], 15, Main.TEXT, true));
            line.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (rows.size() % 2 == 1) line.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1));
    }

    /** «2026-12-19T05:58» → la hora con el formato del sistema (12 o 24 h). */
    private String clockOf(String iso) {
        try {
            java.text.SimpleDateFormat in = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.US);
            java.text.DateFormat out = android.text.format.DateFormat.getTimeFormat(act);
            in.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            out.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));   // ya es hora local del lugar: no se convierte
            return out.format(in.parse(iso));
        } catch (Throwable e) {
            return iso.length() >= 16 ? iso.substring(11, 16) : iso;
        }
    }

    void showWeatherDetail() {
        final Weather.Now n = act.weatherNow;
        if (!act.prefs.getBoolean("weather_on", true)) { act.toast("El clima está apagado en Ajustes → Mapa y clima"); return; }
        if (n == null) { act.toast(Double.isNaN(act.wLat) ? "Esperando la ubicación para el clima…" : "Cargando el clima…"); act.refreshWeatherNow(); return; }
        int pad = (int) (20 * act.s);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, pad / 2);

        LinearLayout head = new LinearLayout(act);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(act.icon(Weather.icon(n.code, n.day), 48), new LinearLayout.LayoutParams((int) (48 * act.s), (int) (48 * act.s)));
        TextView big = act.tv(deg(n.temp) + n.unit, 40, Main.TEXT, true);
        big.setPadding((int) (14 * act.s), 0, (int) (16 * act.s), 0);
        head.addView(big);
        LinearLayout hc = new LinearLayout(act);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.addView(act.tv(Weather.describe(n.code), 17, Main.TEXT, true));
        // sensación, humedad y viento van en DETALLES, debajo
        head.addView(hc, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(head);
        addWeatherDetails(box, n);

        if (!n.hours.isEmpty()) {
            TextView ht = act.tv("PRÓXIMAS HORAS", 11, Main.MUTED, true);
            ht.setPadding(0, (int) (16 * act.s), 0, (int) (6 * act.s));
            box.addView(ht);
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(act);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout hrow = new LinearLayout(act);
            for (int i = 0; i < n.hours.size(); i++) {
                Weather.Hour hr = n.hours.get(i);
                LinearLayout c = new LinearLayout(act);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setGravity(Gravity.CENTER_HORIZONTAL);
                c.addView(act.tv(i == 0 ? I18n.t("Ahora") : hourLabel(hr.hour), 11, Main.MUTED, false));
                c.addView(act.icon(Weather.icon(hr.code, hr.day), 22), new LinearLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s)));
                c.addView(act.tv(deg(hr.temp), 14, Main.TEXT, true));
                c.addView(rainView(hr.rain, 10, Gravity.CENTER_HORIZONTAL));
                hrow.addView(c, new LinearLayout.LayoutParams((int) (64 * act.s), -2));
            }
            hs.addView(hrow);
            box.addView(hs);
        }
        if (n.days.size() > 1) {
            TextView dt = act.tv("PRÓXIMOS DÍAS", 11, Main.MUTED, true);
            dt.setPadding(0, (int) (14 * act.s), 0, (int) (4 * act.s));
            box.addView(dt);
            java.text.SimpleDateFormat in = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            for (int i = 0; i < n.days.size(); i++) {
                Weather.Day d = n.days.get(i);
                String name;
                if (i == 0) name = I18n.t("Hoy");
                else {
                    try { name = I18n.sdf("EEEE").format(in.parse(d.date)); } catch (Throwable e) { name = d.date; }
                    if (name.length() > 0) name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
                }
                LinearLayout r = new LinearLayout(act);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(0, (int) (4 * act.s), 0, (int) (4 * act.s));
                r.addView(act.tv(name, 14, Main.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
                r.addView(act.icon(Weather.icon(d.code, true), 20), new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
                r.addView(rainView(d.rain, 12, Gravity.RIGHT | Gravity.CENTER_VERTICAL), new LinearLayout.LayoutParams((int) (64 * act.s), -2));
                TextView t = act.tv(deg(d.hi) + " / " + deg(d.lo), 14, Main.TEXT, true);
                t.setGravity(Gravity.RIGHT);
                r.addView(t, new LinearLayout.LayoutParams((int) (100 * act.s), -2));
                box.addView(r);
            }
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.addView(box);
        new TB(act, Main.dlg())
            .setTitle(n.city != null ? n.city : I18n.t("Clima"))
            .setView(sv)
            .setPositiveButton("Cerrar", null)
            .show();
    }

    /** Botón de proyección: ícono + título + subtítulo (el subtítulo se guarda en getTag()). */
    View projButton(String ic, String title, int color, boolean filled) {
        LinearLayout b = new LinearLayout(act);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(act.round(color, 14));
        b.setPadding((int) (12 * act.s), 0, (int) (8 * act.s), 0);
        ImageView pic = act.icon(ic, 26);
        if (filled) pic.clearColorFilter();
        b.addView(pic, new LinearLayout.LayoutParams((int) (26 * act.s), (int) (26 * act.s)));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (10 * act.s), 0, 0, 0);
        col.addView(act.tv(title, 15, filled ? Color.WHITE : Main.TEXT, true));
        TextView sub = act.tv("", 11, filled ? 0xD9FFFFFF : Main.MUTED, false);
        sub.setPadding(0, (int) (3 * act.s), 0, 0);
        col.addView(sub);
        b.addView(col, new LinearLayout.LayoutParams(-1, -2));
        b.setTag(sub);
        return b;
    }

    // ── mapa en vivo ──

    // Lint (MissingPermission): sin permiso de ubicación la SecurityException se atrapa en cada proveedor
    @android.annotation.SuppressLint("MissingPermission")
    void seedLastLocation() {
        Location best = null;
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "passive"}) {
            try {
                Location l = act.lm.getLastKnownLocation(p);
                if (validLoc(l) && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        if (best != null) { feedMap(best); return; }
        // #37: la pantalla no recuerda ninguna ubicación buena (o solo el 0,0): se usa la última que guardó iGARAGE.
        // Solo ubica el mapa; no pasa por la navegación para no recalcular con una posición vieja.
        Location sv = savedLoc();
        if (sv == null) return;
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) { act.wLat = sv.getLatitude(); act.wLon = sv.getLongitude(); }
        if (act.liveMap != null && !act.liveMap.hasFix()) {
            act.liveMap.setPosition(sv.getLatitude(), sv.getLongitude(), Float.NaN, 0);
            act.liveMap.setVisibility(View.VISIBLE);
            updateMapTag();
        }
    }

    /**
     * #37 (jothaxc): algunas pantallas mandan 0,0 («Null Island», en medio del mar) cuando no hay señal, en túneles
     * o al arrancar. Eso no es una ubicación: se ignora en el mapa, la navegación, el clima y el amanecer.
     */
    static boolean validLoc(Location l) {
        if (l == null) return false;
        double la = l.getLatitude(), lo = l.getLongitude();
        if (Double.isNaN(la) || Double.isNaN(lo) || Math.abs(la) > 90 || Math.abs(lo) > 180) return false;
        return Math.abs(la) > 0.0001 || Math.abs(lo) > 0.0001;
    }

    long locSavedAt;

    /** Guarda la última ubicación buena del GPS (cada 2 min como mucho) para cuando la pantalla arranque sin señal. */
    void saveLoc(Location l) {
        long now = SystemClock.elapsedRealtime();
        if (locSavedAt != 0 && now - locSavedAt < 120000) return;
        locSavedAt = now;
        act.prefs.edit().putFloat("last_lat", (float) l.getLatitude()).putFloat("last_lon", (float) l.getLongitude()).apply();
    }

    Location savedLoc() {
        if (act.prefs == null || !act.prefs.contains("last_lat")) return null;
        Location l = new Location("saved");
        l.setLatitude(act.prefs.getFloat("last_lat", 0));
        l.setLongitude(act.prefs.getFloat("last_lon", 0));
        return validLoc(l) ? l : null;
    }

    void feedMap(Location l) {
        if (l != null && !validLoc(l)) return;
        if (l != null) {
            act.wLat = l.getLatitude(); act.wLon = l.getLongitude();
            if (Nav.active != null) {
                Nav.onLocation(act, l, useMph(), new Runnable() {
                    public void run() {
                        if (Nav.active == null) {
                            LiveMapView.headingUp = act.prefs.getBoolean("map_heading", false);
                            act.toast("Llegaste a tu destino");
                        }
                        updateNavHud();
                        if (act.liveMap != null) act.liveMap.invalidate();
                    }
                });
                updateNavHud();
            }
        }
        if (act.liveMap == null || l == null) return;
        float kmh = l.hasSpeed() ? l.getSpeed() * 3.6f : 0;
        act.liveMap.setPosition(l.getLatitude(), l.getLongitude(), l.hasBearing() && kmh > 4 ? l.getBearing() : Float.NaN, kmh);
        // 2.43 (#85): nombre de la calle debajo de la flecha (del archivo .map o por internet, con calma)
        if (LiveMapView.roadLabel && !act.roadDemo) RoadName.update(act, l.getLatitude(), l.getLongitude(), l.hasBearing() && kmh > 4 ? l.getBearing() : Float.NaN);
        act.liveMap.setVisibility(View.VISIBLE);
        updateMapTag();
    }

    /** km/h o mph: lo elegido, o mph en EE. UU., Reino Unido, Liberia y Birmania. */
    boolean useMph() {
        String u = act.prefs.getString("speed_unit", "auto");
        if ("mph".equals(u)) return true;
        if ("kmh".equals(u)) return false;
        String c = java.util.Locale.getDefault().getCountry();
        return "US".equals(c) || "GB".equals(c) || "LR".equals(c) || "MM".equals(c);
    }

    /** 0 = bien (o buscando señal), 1 = iGARAGE sin permiso de ubicación, 2 = ubicación del equipo apagada. */
    int gpsState() {
        try {
            if (Main.SDK >= 23 && act.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return 1;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            boolean gps = act.lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
            boolean net = false;
            try { net = act.lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER); } catch (Throwable ignored) { Guard.soft(ignored); }
            if (!gps && !net) return 2;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return 0;
    }

    /** Toca el letrero del mapa: pide el permiso o abre los ajustes de ubicación según la causa. */
    void fixGps() {
        int st = gpsState();
        if (st == 1) {
            boolean asked = false;
            if (!act.prefs.getBoolean("loc_asked", false)) {
                try { asked = !Modern.ensurePermissions(act, 78); } catch (Throwable ignored) { Guard.soft(ignored); }
            }
            if (!asked) {
                try {
                    act.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + act.getPackageName()))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    act.toast("Permisos → Ubicación → Permitir");
                } catch (Throwable e) { act.toast("Activa la ubicación para iGARAGE en los ajustes de la pantalla"); }
            }
            act.prefs.edit().putBoolean("loc_asked", true).apply();
        } else if (st == 2) {
            try {
                act.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                act.toast("Activa la ubicación (GPS)");
            } catch (Throwable e) { act.toast("Activa la ubicación (GPS) en los ajustes de la pantalla"); }
        } else {
            showMapDiag();
        }
    }

    /** Diagnóstico del mapa con la causa del GPS arriba. */
    String mapDiag() {
        int st = gpsState();
        boolean gpsOn = false, netOn = false;
        try { gpsOn = act.lm.isProviderEnabled(LocationManager.GPS_PROVIDER); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { netOn = act.lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER); } catch (Throwable ignored) { Guard.soft(ignored); }
        boolean hasGps = false;
        try { hasGps = act.lm.getProvider(LocationManager.GPS_PROVIDER) != null; } catch (Throwable ignored) { Guard.soft(ignored); }
        long ago = act.lastFixAny > 0 ? (SystemClock.elapsedRealtime() - act.lastFixAny) / 1000 : -1;
        String head = "Permiso de ubicación: " + (st == 1 ? "NO (toca el letrero del mapa)" : "sí")
            + "\nGPS del equipo: " + (!hasGps ? "no encontrado" : gpsOn ? "encendido" : "apagado")
            + " · ubicación por red: " + (netOn ? "encendida" : "apagada")
            + "\nÚltima señal: " + (ago < 0 ? "ninguna desde que abrió iGARAGE" : ago < 120 ? "hace " + ago + " s" : "hace " + (ago / 60) + " min")
            + (act.gpsStartAt > 0 ? "\nBuscando desde hace " + ((SystemClock.elapsedRealtime() - act.gpsStartAt) / 60000) + " min" : "");
        return I18n.lines(head + "\n\n" + (act.liveMap != null ? act.liveMap.diag() : "Mapa en vivo apagado"));
    }

    void showMapDiag() {
        new TB(act, Main.dlg()).diag().setTitle("Diagnóstico del mapa").setMessage(mapDiag()).setPositiveButton("OK", null).show();
    }

    /**
     * Toque largo en el mapa con la navegación integrada: alfiler en el punto y «Navegar hasta aquí» (solo Navegar y
     * Cancelar; las paradas siguen en el botón del navegador y el diagnóstico en Ajustes → Mapa).
     */
    void askNavHere(double lat, double lon) {
        final Nav.Place p = Nav.pointPlace(lat, lon);
        final TextView where = act.tv("", 16, Main.SOFT, false);
        where.setSingleLine(false);
        where.setMaxLines(4);
        where.setGravity(Gravity.CENTER_HORIZONTAL);
        where.setLineSpacing(0, 1.22f);
        where.setPadding((int) (28 * act.s), (int) (4 * act.s), (int) (28 * act.s), (int) (12 * act.s));
        where.setText(p.name + "\n" + p.sub);
        final boolean[] open = {true};
        Nav.reverse(act, lat, lon, new Nav.SearchCb() {
            public void onResult(List<Nav.Place> places, String error) {
                if (!open[0] || places == null || places.isEmpty()) return;
                Nav.Place r = places.get(0);   // el nombre de la dirección; las coordenadas siguen siendo las tocadas
                p.name = r.name;
                p.sub = r.sub;
                where.setText(r.sub != null && r.sub.length() > 0 ? r.name + "\n" + r.sub : r.name);
            }
        });
        AlertDialog d = new TB(act, Main.dlg()).setTitle("Navegar hasta aquí").setView(where)
            .setPositiveButton("Navegar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface di, int w) { act.carbonoUi.startInternalNav(p); }
            })
            .setNegativeButton("Cancelar", null)
            .create();
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface di) {
                open[0] = false;
                if (act.liveMap != null) act.liveMap.setPin(Double.NaN, 0);
            }
        });
        if (act.liveMap != null) {
            act.liveMap.setPin(lat, lon);
            // la ventana va al lado contrario del alfiler, para que se vea dónde se tocó
            int[] at = new int[2];
            act.liveMap.getLocationOnScreen(at);
            float x = at[0] + act.liveMap.pressX(), y = at[1] + act.liveMap.pressY();
            android.util.DisplayMetrics dm = act.getResources().getDisplayMetrics();
            Window w = d.getWindow();
            if (w != null) {
                WindowManager.LayoutParams lp = w.getAttributes();
                if (dm.widthPixels >= dm.heightPixels) {
                    w.setGravity((x > dm.widthPixels / 2f ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
                    lp.x = (int) (16 * act.s);
                } else {
                    w.setGravity((y > dm.heightPixels / 2f ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL);
                    lp.y = (int) (16 * act.s);
                }
                w.setAttributes(lp);
            }
        }
        d.show();
    }

    void updateMapTag() {
        if (act.mapTagTv == null) return;
        boolean live = act.lastFix > 0;
        int st = gpsState();
        if (!act.prefs.getBoolean("map_live", true)) act.mapTagTv.setText(I18n.t("Mapa en vivo apagado"));
        else if (!live && st == 1) act.mapTagTv.setText(I18n.t("Sin permiso de ubicación · toca aquí"));
        else if (!live && st == 2) act.mapTagTv.setText(I18n.t("Ubicación apagada · toca aquí"));
        else if (act.liveMap == null || !act.liveMap.hasFix())
            act.mapTagTv.setText(I18n.t(act.gpsStartAt > 0 && SystemClock.elapsedRealtime() - act.gpsStartAt > 180000 ? "Sin señal GPS · toca aquí" : "Buscando GPS…"));
        else if (act.liveMap.usingFile()) act.mapTagTv.setText(I18n.t(live ? "Mapa sin conexión" : "Sin señal GPS · mapa sin conexión"));
        else if (act.liveMap.offline()) act.mapTagTv.setText(I18n.t(live ? "En vivo · sin internet" : "Sin señal GPS ni internet"));
        else act.mapTagTv.setText(I18n.t(live ? "Mapa en vivo" : "Sin señal GPS · última posición"));
        if (act.ckEmpty != null) {   // Sport Cockpit: el estado en el círculo mientras el mapa no tiene posición
            boolean empty = act.liveMap == null || !act.liveMap.hasFix();
            act.ckEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            if (empty) act.ckEmptyTv.setText(act.mapTagTv.getText());
        }
        if (act.mapEmpty != null) {   // Faro, Carbono y tarjetas: igual en el centro de su mapa
            boolean empty = act.liveMap == null || !act.liveMap.hasFix();
            act.mapEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            if (empty) act.mapEmptyTv.setText(act.mapTagTv.getText());
        }
        act.faroUi.updateFaroPill();
    }

    void updateNavHud() {
        Nav.Route r = Nav.active;
        boolean mph = useMph();
        Nav.Step st = Nav.currentStep();
        if (act.topNavPill != null) {
            boolean showPill = r != null && (!act.showMap || !act.prefs.getBoolean("map_live", true));
            act.topNavPill.setVisibility(showPill ? View.VISIBLE : View.GONE);
            if (showPill) {
                if (act.topNavIc != null) act.topNavIc.setIcon(st != null ? st.icon : 0);
                if (act.topNavDistTv != null) {
                    String td = Nav.rerouting ? I18n.t("Recalculando…")
                        : Nav.offlineOffRoute ? Nav.fmtStepDist(Nav.offRouteM, mph)
                        : Nav.fmtStepDist(Nav.distToStepM, mph);
                    act.topNavDistTv.setText(td);
                }
            }
        }
        if (act.navHud == null || act.mapTagBox == null) return;
        if (r == null) {
            act.navHud.setVisibility(View.GONE);
            if (act.navLaneBox != null) act.navLaneBox.setVisibility(View.GONE);
            if (act.speedSignTv != null) act.speedSignTv.setVisibility(View.GONE);
            if (act.camBadgeTv != null) act.camBadgeTv.setVisibility(View.GONE);
            act.mapTagBox.setVisibility(View.VISIBLE);
            return;
        }
        act.mapTagBox.setVisibility(View.GONE);
        act.navHud.setVisibility(View.VISIBLE);
        if (act.navTurnIc != null) act.navTurnIc.setIcon(st != null ? st.icon : 0);
        if (act.navEtaTv != null) {
            String eta = Nav.fmtEta(act, Nav.remDurS, Nav.remDistM, mph);
            if ("map".equals(r.source) && r.offline) eta = eta + " · " + I18n.t("aproximada");
            int dMin = (int) Math.round(Nav.trafficDelayS / 60.0);
            if (dMin >= 1) {
                eta = eta + " (+" + dMin + " min)";
                act.navEtaTv.setTextColor(dMin >= 8 ? 0xFFE63946 : 0xFFF5A623);   // rojo fijo: Main.RED es el acento del tema
            } else {
                act.navEtaTv.setTextColor(Main.MUTED);
            }
            act.navEtaTv.setText(eta);
        }
        if (act.navLaneBox != null && act.navLaneView != null) {
            // guía de carriles: para una próxima versión (opcional, sin ajuste todavía)
            if (act.prefs.getBoolean("nav_lanes", false) && st != null && st.lanes != null && st.lanes.length > 0 && Nav.distToStepM <= 1200) {
                act.navLaneView.setLanes(st.lanes);
                act.navLaneBox.setVisibility(View.VISIBLE);
            } else {
                act.navLaneBox.setVisibility(View.GONE);
            }
        }
        if (act.speedSignTv != null) {
            if (Nav.curSpeedLimitKmh > 0 && act.prefs.getBoolean("nav_speed_alert", false)) {
                int val = mph ? Math.max(5, (int) (Math.round((Nav.curSpeedLimitKmh / 1.60934) / 5.0) * 5)) : Nav.curSpeedLimitKmh;
                GradientDrawable sg = new GradientDrawable();
                sg.setShape(GradientDrawable.OVAL);
                if (Nav.speedingAlert) {
                    sg.setColor(0xFFD92B2B);
                    act.speedSignTv.setTextColor(Color.WHITE);
                } else {
                    sg.setColor(0xFFFDFDFE);
                    sg.setStroke(Math.max(2, (int) (4 * act.s)), 0xFFD92B2B);
                    act.speedSignTv.setTextColor(0xFF181A1F);
                }
                act.speedSignTv.setBackground(sg);
                act.speedSignTv.setText(String.valueOf(val));
                act.speedSignTv.setVisibility(View.VISIBLE);
            } else {
                act.speedSignTv.setVisibility(View.GONE);
            }
        }
        if (act.camBadgeTv != null) {
            if (Nav.nearbyCamera != null && Nav.nearbyCameraDistM >= 0 && act.prefs.getBoolean("nav_speed_cams", false)) {
                act.camBadgeTv.setText(I18n.t("Radar") + " · " + Nav.fmtStepDist(Nav.nearbyCameraDistM, mph));
                act.camBadgeTv.setVisibility(View.VISIBLE);
            } else {
                act.camBadgeTv.setVisibility(View.GONE);
            }
        }
        String stepTxt = st != null && st.instruction != null ? I18n.t(st.instruction) : (r.destName != null ? r.destName : "");
        if (Nav.rerouting) {
            if (act.navDistTv != null) act.navDistTv.setText(I18n.t("Recalculando…"));
            if (act.navStepTv != null) act.navStepTv.setText(stepTxt);
        } else if (Nav.offlineOffRoute) {
            if (act.navDistTv != null) act.navDistTv.setText(Nav.fmtStepDist(Nav.offRouteM, mph));
            if (act.navStepTv != null) act.navStepTv.setText(I18n.t("Sin conexión · vuelve a la ruta"));
        } else {
            if (act.navDistTv != null) act.navDistTv.setText(Nav.fmtStepDist(Nav.distToStepM, mph));
            if (act.navStepTv != null) act.navStepTv.setText(stepTxt);
        }
    }

    void buildAudioCard() {
        final FrameLayout card = act.card(act.audX, act.rowY, act.audW, act.cardH, Main.CARD);
        // contenido centrado: la tarjeta es más ancha sin la del vehículo y más alta con la barra compacta
        final float dx = (act.audW - 248) / 2, dy = (act.cardH - 380) / 2;
        final TextView audioLbl = act.tv("AUDIO", 11, Main.MUTED, true);
        act.placeWrap(card, audioLbl, 18, 14);
        act.sourceTv = act.tv("", 11, Main.RED, true);
        act.sourceTv.setGravity(Gravity.RIGHT);
        act.sourceTv.setSingleLine(true);
        act.sourceTv.setPadding(0, 0, (int) (4 * act.s), 0);   // la última letra en negrita se recortaba en Android 11
        act.place(card, act.sourceTv, 70, 14, act.audW - 88, 18);   // ancho de sobra: en Android 11 «BLUETOOTH» salía cortado
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        // Tarjeta alta (barra lateral): diseño vertical que llena el alto en vez de dejar espacio vacío (Andrés, Picanto)
        act.tallPlayer = act.cardH - 380 >= 60 || act.shortVertical;   // vertical bajo: el mismo diseño, calculado con el alto real
        final View prev, play, next;
        if (act.vertical && act.cardH < 240) {
            // Franja ancha (vertical sin la tarjeta del vehículo): carátula a la izquierda, canción al centro y
            // botones grandes a la derecha
            act.tallPlayer = false;
            float A = act.cardH - 28, tx = 14 + A + 18, bs = 60, ps = 78, gap = 10;
            float bx = act.audW - 18 - (bs * 2 + ps + gap * 2), tw = bx - tx - 12;
            act.place(card, act.playerArt, 14, 14, A, A);
            card.removeView(audioLbl);
            card.removeView(act.sourceTv);
            act.sourceTv.setGravity(Gravity.LEFT);
            act.place(card, act.sourceTv, tx, 22, tw, 18);
            act.trackTv = act.tv("Nada sonando", 20, Main.TEXT, true);
            act.place(card, act.trackTv, tx, 46, tw, 30);
            act.artistTv = act.tv("Radio, Bluetooth o USB", 14, Main.MUTED, false);
            act.place(card, act.artistTv, tx, 80, tw, 22);
            act.timePosTv = act.tv("", 13, Main.MUTED, false);
            act.place(card, act.timePosTv, tx, 108, tw, 20);
            prev = act.circleIcon("skip_previous", bs, bs / 2, Main.BTN);
            play = act.circleIcon("play_arrow", ps, ps * 0.47f, Main.RED);
            next = act.circleIcon("skip_next", bs, bs / 2, Main.BTN);
            act.place(card, prev, bx, (act.cardH - bs) / 2, bs, bs);
            act.place(card, play, bx + bs + gap, (act.cardH - ps) / 2, ps, ps);
            act.place(card, next, bx + bs + gap + ps + gap, (act.cardH - bs) / 2, bs, bs);
        } else if (act.tallPlayer) {
            boolean big = act.audW >= 290, low = act.cardH < 380;
            float bs = low ? 52 : big ? 66 : 60, ps = low ? 66 : big ? 86 : 76, gap = big ? 12 : 10;
            float yb = act.cardH - (low ? 16 : 22) - ps;    // botones abajo
            float yt = yb - 18 - 18;                    // tiempo (el avance lo muestra el anillo de la carátula)
            float ya = yt - 6 - 20;                     // artista
            float yti = ya - 28;                        // canción
            float area = yti - 10 - 38;
            float A = Math.min(act.audW - 56, area);
            act.place(card, act.playerArt, (act.audW - A) / 2, 38 + (area - A) / 2, A, A);
            act.trackTv = act.tv("Nada sonando", 19, Main.TEXT, true);
            act.trackTv.setGravity(Gravity.CENTER_HORIZONTAL);
            act.trackTv.setSingleLine(true);
            act.trackTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            act.place(card, act.trackTv, 18, yti, act.audW - 36, 26);
            act.artistTv = act.tv("Radio, Bluetooth o USB", 14, Main.MUTED, false);
            act.artistTv.setGravity(Gravity.CENTER_HORIZONTAL);
            act.artistTv.setSingleLine(true);
            act.artistTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            act.place(card, act.artistTv, 18, ya, act.audW - 36, 20);
            act.timePosTv = act.tv("", 13, Main.MUTED, false);
            act.timePosTv.setGravity(Gravity.CENTER_HORIZONTAL);
            act.place(card, act.timePosTv, 18, yt, act.audW - 36, 18);
            prev = act.circleIcon("skip_previous", bs, bs / 2, Main.BTN);
            play = act.circleIcon("play_arrow", ps, ps * 0.47f, Main.RED);
            next = act.circleIcon("skip_next", bs, bs / 2, Main.BTN);
            float x0 = (act.audW - (bs * 2 + ps + gap * 2)) / 2;
            act.place(card, prev, x0, yb + (ps - bs) / 2, bs, bs);
            act.place(card, play, x0 + bs + gap, yb, ps, ps);
            act.place(card, next, x0 + bs + gap + ps + gap, yb + (ps - bs) / 2, bs, bs);
        } else {
        // carátula un poco más chica y textos más arriba y más altos: con fuentes de sistema altas (Android 13+)
        // la última línea quedaba cortada contra el botón ▶ (issue #18)
        act.place(card, act.playerArt, 38 + dx, 32 + dy, 172, 172);
        act.trackTv = act.tv("Nada sonando", 17, Main.TEXT, true);
        act.trackTv.setGravity(Gravity.CENTER);
        act.place(card, act.trackTv, 14, 210 + dy, act.audW - 28, 28);
        act.artistTv = act.tv("Radio, Bluetooth o USB", 13, Main.MUTED, false);
        act.artistTv.setGravity(Gravity.CENTER);
        act.place(card, act.artistTv, 14, 240 + dy, act.audW - 28, 22);
        act.timePosTv = act.tv("", 12, Main.MUTED, false);
        act.timePosTv.setGravity(Gravity.CENTER);
        act.place(card, act.timePosTv, 14, 264 + dy, act.audW - 28, 20);
        // botones más grandes (antes 52/64): se tocan mejor con el carro en marcha
        prev = act.circleIcon("skip_previous", 60, 30, Main.BTN);
        play = act.circleIcon("play_arrow", 74, 36, Main.RED);
        next = act.circleIcon("skip_next", 60, 30, Main.BTN);
        act.place(card, prev, 20 + dx, 300 + dy, 60, 60);
        act.place(card, play, 87 + dx, 293 + dy, 74, 74);
        act.place(card, next, 168 + dx, 300 + dy, 60, 60);
        }
        act.playIc = (ImageView) ((FrameLayout) play).getChildAt(0);
        final View.OnClickListener goPrev = act.mediaClick(KeyEvent.KEYCODE_MEDIA_PREVIOUS), goNext = act.mediaClick(KeyEvent.KEYCODE_MEDIA_NEXT);
        prev.setOnClickListener(goPrev);
        play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        next.setOnClickListener(goNext);
        // deslizar sobre la tarjeta: ← siguiente canción, → anterior (como pasar páginas)
        card.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getX(); y0 = e.getY(); return false; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return false;
                float dx = e.getX() - x0, dy = e.getY() - y0;
                if (Math.abs(dx) < 60 * act.s || Math.abs(dx) < 2 * Math.abs(dy)) return false;
                MotionEvent c = MotionEvent.obtain(e);
                c.setAction(MotionEvent.ACTION_CANCEL);
                v.onTouchEvent(c);   // que no cuente como toque (abrir la app) ni como toque largo
                c.recycle();
                final boolean nextSong = dx < 0;
                (nextSong ? goNext : goPrev).onClick(v);
                act.playerArt.animate().translationX((nextSong ? -24 : 24) * act.s).setDuration(120).withEndAction(new Runnable() {
                    public void run() { act.playerArt.animate().translationX(0).setDuration(160); }
                });
                return true;
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { act.showPlayerDiag(); return true; }
        });
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.carbonoUi.openMusicApp(); }
        });
        act.exportarBt.renderTrack();
        // Oculta (2.18): se arma igual (la música sigue actualizándose sin fallar) pero no se muestra
        if (!act.showPlayer) act.board.removeView(card);
    }

    void buildWebCard() {
        FrameLayout card = act.card(760 + act.ex, 260, 248, 184, Main.CARD);
        FrameLayout ic = new FrameLayout(act);
        ic.setBackground(act.round(Main.RED_DARK, 16));
        ImageView g = act.icon("public", 30);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (30 * act.s), (int) (30 * act.s));
        lp.gravity = Gravity.CENTER;
        ic.addView(g, lp);
        act.place(card, ic, 18, 20, 56, 56);
        act.placeWrap(card, act.tv("Navegador", 18, Main.TEXT, true), 18, 94);
        act.placeWrap(card, act.tv("Internet desde la pantalla", 12, Main.MUTED, false), 18, 122);
        TextView arrow = act.tv("›", 26, Main.RED, false);
        act.placeWrap(card, arrow, 214, 130);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { act.inicioPred.openBrowser(); }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { act.inicioPred.pickFor("web", "Navegador"); return true; }
        });
    }
}
