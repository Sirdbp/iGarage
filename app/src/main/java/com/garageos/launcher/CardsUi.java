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
final class CardsUi {
    final Main act;

    CardsUi(Main act) { this.act = act; }


    // ───────────────────────── tema premium «Premium Cards» (2.39, Bloque 25) ─────────────────────────
    // Horizontal: barra de arriba (Android Auto y CarPlay a la izquierda, el logo al centro; velocidad, Wi-Fi,
    // Bluetooth, temperatura y Ajustes a la derecha; sin hora: la hora va en su tarjeta). Tres columnas: el
    // reproductor alto a la izquierda, el mapa en el centro y a la derecha la hora en grande, el clima con los próximos
    // días y el próximo mantenimiento con tres accesos a apps. La barra de apps va abajo (como la referencia) o en una
    // franja a la izquierda o a la derecha; a los costados, las tarjetas llegan hasta abajo.
    // El reproductor se esconde deslizándolo hacia la izquierda (o con su flechita): el mapa ya está debajo y su borde
    // izquierdo se corre cuadro a cuadro hasta ocupar el espacio (LiveMapView.setLeftInset), sin rearmar la pantalla.
    // Vertical: el mapa con el reproductor arriba; debajo, la hora y el clima en una fila y el mantenimiento con los
    // accesos; la barra abajo o a un costado.

    private String cdDock = "bottom";
    /** Hasta dónde tapa el reproductor el mapa (abierto), y cuánto lo tapa ahora (cambia mientras se anima). */
    float cdInsetOpen, cdInsetNow;
    /** 2.42 (#91): reproductor a la derecha (la columna de la hora, el clima y el mantenimiento pasa a la izquierda). */
    boolean cdRight;
    /** Lo que va sobre el mapa y se corre con su borde izquierdo (entero o a la mitad, si va centrado). */
    final List<View> cdMapShift = new ArrayList<View>(), cdMapShiftHalf = new ArrayList<View>();
    float cdWxDaysW, cdWxDaysH, cdMaintW, cdMaintH;
    /** Alto y arriba del reproductor (en la distribución de siempre, los del mapa). */
    float cdPlY, cdPlH;
    /** Tema propio con distribución libre («boxes» de iGarage Studio 1.1). */
    boolean cdFree;
    /** Cuadro de cada función que va sola (para su forma) y los cuadros con varias funciones, con su rectángulo. */
    final java.util.Map<String, Custom.Box> cdBoxOf = new java.util.HashMap<String, Custom.Box>();
    final List<Custom.Box> cdMulti = new ArrayList<Custom.Box>();
    final List<float[]> cdMultiR = new ArrayList<float[]>();

    void cardsMetrics() {
        float W0 = act.auroraUi.premW(), H = act.boardH, m = 12, gap = 12;
        act.premHeadH = 0;
        act.premWide = false;
        String d = act.noDock ? "none" : act.prefs.getString("cards_dock", "bottom");
        if (!"left".equals(d) && !"right".equals(d) && !"none".equals(d)) d = "bottom";
        cdDock = d;
        boolean side = "left".equals(d) || "right".equals(d);
        act.cdRailW = side ? (act.vertical ? 80 : 84) : 0;
        act.cdRailX = "right".equals(d) ? W0 - act.cdRailW : 0;
        float x0 = "left".equals(d) ? act.cdRailW + m : m, x1 = "right".equals(d) ? W0 - act.cdRailW - m : W0 - m;
        act.cdTopH = 38;
        act.cbTopH = act.cdTopH;   // las píldoras de Android Auto y CarPlay (carbProj) toman de aquí su radio
        float top = 8 + act.cdTopH + 8;
        boolean bottomDock = "bottom".equals(d);
        act.premPillH = bottomDock ? (act.vertical ? 76 : 66) : 0;
        act.cdDockH = act.premPillH; act.cdDockX = x0; act.cdDockW = x1 - x0; act.cdDockY = H - 6 - act.cdDockH;
        act.dockTop = bottomDock ? act.cdDockY : H;
        float bottom = bottomDock ? act.cdDockY - 8 : H - m;
        act.cdBodyX = x0; act.cdBodyY = top; act.cdBodyW = x1 - x0; act.cdBodyH = bottom - top;
        boolean wx = act.prefs.getBoolean("weather_on", true);
        if (act.vertical) {
            float rowH = act.shortVertical ? 150 : 184, mtH = act.shortVertical ? 116 : 132;
            act.cdMtX = x0; act.cdMtW = act.cdBodyW; act.cdMtH = mtH; act.cdMtY = bottom - mtH;
            float rowY = act.cdMtY - gap - rowH;
            act.mapX = x0; act.mapY = top; act.mapW = act.cdBodyW; act.mapH = Math.max(160, rowY - gap - top);
            act.cdPlW = act.showPlayer ? Math.min(340, Math.max(250, act.mapW * 0.44f)) : 0;
            float cw = wx ? (act.cdBodyW - gap) * 0.46f : act.cdBodyW;
            act.cdClkX = x0; act.cdClkY = rowY; act.cdClkW = cw; act.cdClkH = rowH;
            act.cdWxX = x0 + cw + gap; act.cdWxY = rowY; act.cdWxW = wx ? act.cdBodyW - cw - gap : 0; act.cdWxH = rowH;
        } else {
            // con el reproductor a la derecha (#91) las columnas van en espejo: hora/clima/mantenimiento, mapa, reproductor
            boolean pr = act.showPlayer && "right".equals(act.prefs.getString("cards_player", "left"));
            float rw = 296 + Math.min(64, Math.max(0, act.ex) / 5f), rx = pr ? x0 : x1 - rw;
            act.mapX = pr ? x0 + rw + gap : x0; act.mapY = top; act.mapW = x1 - x0 - rw - gap; act.mapH = act.cdBodyH;
            act.cdPlW = act.showPlayer ? 296 + Math.min(64, Math.max(0, act.ex) / 5f) : 0;
            if (act.cdPlW > 0 && act.mapW - act.cdPlW - gap < 240) act.cdPlW = Math.max(236, act.mapW - gap - 240);
            float avail = act.cdBodyH - (wx ? 2 : 1) * gap;
            if (wx) {
                act.cdClkH = Math.round(avail * 0.30f);
                act.cdWxH = Math.round(avail * 0.37f);
                act.cdMtH = avail - act.cdClkH - act.cdWxH;
            } else {
                act.cdClkH = Math.round(avail * 0.48f);
                act.cdWxH = 0;
                act.cdMtH = avail - act.cdClkH;
            }
            act.cdClkX = act.cdWxX = act.cdMtX = rx;
            act.cdClkW = act.cdMtW = rw;
            act.cdWxW = wx ? rw : 0;
            act.cdClkY = top;
            act.cdWxY = top + act.cdClkH + gap;
            act.cdMtY = wx ? act.cdWxY + act.cdWxH + gap : act.cdClkY + act.cdClkH + gap;
        }
        cdRight = act.cdPlW > 0 && "right".equals(act.prefs.getString("cards_player", "left"));
        act.cdPlX = cdRight ? act.mapX + act.mapW - act.cdPlW : x0;
        cdInsetOpen = act.cdPlW > 0 ? act.cdPlW + gap : 0;
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
        cdPlY = act.mapY; cdPlH = act.mapH;
        Custom.Box[] bl = Prem.ix3() ? (act.vertical ? Ix3.portrait : Ix3.wide)
            : !Cards.mine() || Custom.boxes == null ? null
            : !act.vertical ? Custom.boxes : Custom.boxesP != null ? Custom.boxesP : Custom.autoPortrait(Custom.boxes);
        compact = null; expanded=false; leftStack=null; expandButton=null; playerClip=null;
        cdFree = bl != null;
        cdBoxOf.clear(); cdMulti.clear(); cdMultiR.clear();
        if (cdFree) freeMetrics(W0, H, bl);
    }

    /**
     * Distribución libre del tema propio: cada cuadro en su rectángulo de la rejilla de 12×8 (debajo de la barra de
     * arriba). Lo que no está en la lista no se crea. El reproductor ya no tapa el mapa: va en su propio cuadro.
     */
    private float widgetInset, widgetInsetR;   // lo que el mapa de fondo sigue por debajo de las tarjetas, a cada lado
    private CompactMap compact;
    private boolean expanded;
    private BoxHost leftStack;
    private TextView expandButton;
    private View playerClip;

    boolean restorePanels() {
        if(!expanded || expandButton==null) return false;
        expand(false);
        return true;
    }
    private void expand(boolean full) {
        expanded=full;
        int visibility=full?View.GONE:View.VISIBLE;
        if(leftStack!=null)leftStack.setVisibility(visibility);
        if(playerClip!=null)playerClip.setVisibility(visibility);
        if(act.cdPlayerTab!=null)act.cdPlayerTab.setVisibility(full||act.cdPlayerOpen?View.GONE:View.VISIBLE);
        expandButton.setText(full?Ix3Panel.tr("Tarjetas","Cards"):Ix3Panel.tr("Ampliar","Expand"));
        expandButton.setContentDescription(full?Ix3Panel.tr("Mostrar tarjetas","Show cards"):Ix3Panel.tr("Ampliar mapa","Expand map"));
        applyCardsInset(cdInsetNow,true);
    }
    private void mapToggle() {
        expandButton=act.tv("",14,Main.TEXT,true);
        expandButton.setGravity(Gravity.CENTER);
        expandButton.setFocusable(true);
        expandButton.setBackground(act.round(Main.LIGHT?0xf6ffffff:0xf00b1935,12));
        expandButton.setOnClickListener(v->expand(!expanded));
        // abajo a la derecha: arriba lo tapa el aviso de navegación (y tapaba su tiempo y distancia)
        act.place(act.board,expandButton,act.mapX+act.mapW-92-14,act.mapY+act.mapH-48-14,92,48);
        expand(false);
    }
    private boolean compactGrid(Custom.Box[] b) {
        // Editing the grid in iGarage Studio must always take precedence over the preset.
        if (b.length != 4) return false;
        int[] cells = {4,0,8,7, 0,0,4,3, 0,3,4,4, 0,7,12,1};
        for (int i=0;i<4;i++) {
            Custom.Box box=b[i];
            if (Math.round(box.x*12)!=cells[4*i] || Math.round(box.y*8)!=cells[4*i+1]
                    || Math.round(box.w*12)!=cells[4*i+2] || Math.round(box.h*8)!=cells[4*i+3]) return false;
        }
        return b[0].fns.length == 1 && "map".equals(b[0].fns[0])
            && b[1].fns.length == 1 && "music".equals(b[1].fns[0]) && b[1].act.isEmpty()
            && b[2].fns.length > 1 && "vehicle".equals(b[2].fns[0]) && !b[2].swipe
            && "dock".equals(b[3].fns[0]) && b[0].act.isEmpty();
    }
    void freeMetrics(float W0, float H, Custom.Box[] bl) {
        float x0 = 6, x1 = W0 - 6, top = 8 + act.cdTopH + 2, bottom = H - 6, g = 6;
        float FW = x1 - x0, FH = bottom - top;
        if ((Prem.ix3() || (Custom.loaded && Custom.compactMapCards && Custom.mapBehindWidgets)) && !act.vertical && act.showMap
                && compactGrid(bl) && Main.FONT <= 1.10f && act.getResources().getConfiguration().fontScale <= 1.12f) {
            CompactMap candidate = new CompactMap(W0,H,act.getResources().getDisplayMetrics().density / act.s,
                    act.dockLabels,!act.noDock);
            if (candidate.fits() && (act.noDock || W0 >= act.dockCount * candidate.touch)) compact = candidate;
        }
        act.cdRailW = 0; act.premPillH = 0; act.cdDockH = 0; act.cdDockW = 0; act.dockTop = H; cdDock = "none";
        act.cdPlW = 0; act.cdWxW = 0; act.cdClkW = 0; act.cdMtW = 0;
        act.mapX = x0 + g; act.mapY = top + g; act.mapW = FW - 2 * g; act.mapH = FH - 2 * g;
        boolean map = false, wx = act.prefs.getBoolean("weather_on", true);
        cdMapBox = null; cdMapIdx = -1;
        for (int bi = 0; bi < bl.length; bi++) {
            Custom.Box b = bl[bi];
            float x = x0 + b.x * FW + g, y = top + b.y * FH + g;
            float w = b.w * FW - 2 * g, h = b.h * FH - 2 * g;
            java.util.List<String> fns = new java.util.ArrayList<String>();
            if (compact != null) {
                switch (bi) {
                    case 0: x = compact.width + 46; y = 46; w = W0 - x; h = compact.height; break;
                    case 1: x = 14; y = compact.y; w = compact.width; h = compact.player; break;
                    case 2: x = 23; y = compact.y + compact.player + compact.gap; w = compact.width; h = compact.panel; break;
                    case 3: x = 0; y = H - compact.dock; w = W0; h = compact.dock; break;
                }
            }
            for (String f : b.fns) if (fnAvail(f, wx)) fns.add(f);
            // 1.12.13: varias funciones, YouTube o gestos propios → el cuadro va en un BoxHost
            boolean host = fns.size() > 1 || fns.contains("youtube") || (!b.act.isEmpty() && !fns.isEmpty() && !"map".equals(b.fns[0]) && !"dock".equals(b.fns[0]));
            if (host) { cdMulti.add(b); cdMultiR.add(new float[]{x, y, w, h, bi}); continue; }
            String id = fns.size() == 1 ? fns.get(0) : b.fns[0];
            cdBoxOf.put(id, b);
            if ("map".equals(id) && !b.act.isEmpty()) { cdMapBox = b; cdMapIdx = bi; }
            if ("map".equals(id)) { map = true; act.mapX = x; act.mapY = y; act.mapW = w; act.mapH = h; }
            else if ("music".equals(id) && act.showPlayer) { act.cdPlX = x; cdPlY = y; act.cdPlW = w; cdPlH = h; }
            else if ("clock".equals(id)) { act.cdClkX = x; act.cdClkY = y; act.cdClkW = w; act.cdClkH = h; }
            else if ("weather".equals(id) && wx) { act.cdWxX = x; act.cdWxY = y; act.cdWxW = w; act.cdWxH = h; }
            else if ("vehicle".equals(id)) { act.cdMtX = x; act.cdMtY = y; act.cdMtW = w; act.cdMtH = h; }
            else if ("dock".equals(id) && !act.noDock) {
                cdDock = "box"; act.cdDockX = x; act.cdDockY = y; act.cdDockW = w; act.cdDockH = h; act.premPillH = Math.min(w, h);
            }
        }
        if (!map) act.showMap = false;
        cdRight = false;
        cdInsetOpen = 0;
        widgetInset = 0; widgetInsetR = 0;
        // Keep the JSON grid non-overlapping. Extend only the map surface beneath the cards.
        if (map && act.showMap && !act.vertical && (Prem.ix3() ? compact != null : Custom.loaded && Custom.mapBehindWidgets
                && (!Custom.compactMapCards || compact != null)) && act.mapW >= 300) {
            if (compact != null) {   // iX3 compacto: el mapa sigue por debajo de la columna de la izquierda
                if (act.mapX > x0 + g && act.mapX < W0 * .5f) widgetInset = act.mapX;
            } else {   // tema propio: el mapa queda de fondo de lado a lado, sin mover los cuadros
                widgetInset = Math.max(0, act.mapX - (x0 + g));
                widgetInsetR = Math.max(0, (x1 - g) - (act.mapX + act.mapW));
            }
            act.mapX -= widgetInset;
            act.mapW += widgetInset + widgetInsetR;
        }
        act.cardH = act.mapH; act.rowY = act.mapY;
    }

    void buildCards() {
        act.premHeadViews.clear();
        act.faroGauge = null; act.faroBar = null; act.faroWxIc = null; act.faroMaintBox = null; act.faroPillTv = null; act.faroPillIc = null;
        act.carbMaintBox = null; act.carbSetOpen = null;
        cdMapShift.clear(); cdMapShiftHalf.clear();
        act.cdPlayerOuter = null; act.cdPlayerTab = null; act.cdMapShadow = null; act.cdMaintBox = null;
        act.cdPosTv = null; act.cdDurTv = null; act.cdVolTv = null; act.cdCityTv = null; act.cdTopWxTv = null; act.cdTopWxIc = null; act.cdTopWx = null;
        act.cdWxIc = null; act.cdWxDays = null;
        if (act.cdAnim != null) { act.cdAnim.cancel(); act.cdAnim = null; }
        // la velocidad va arriba (si está activada); estos no se ven, pero showSpeed los actualiza
        act.speedTv = act.tv("0", 12, Main.TEXT, true);
        act.gpsDot = new View(act);
        act.gpsTv = act.tv("GPS", 11, Main.MUTED, false);
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 13, Main.MUTED, true);
        act.chipTv = null;
        act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null;
        buildCardsTop();
        final int nTop = act.board.getChildCount();
        if (act.cdRailW > 0) buildCardsRail();
        // en claro, la tarjeta del mapa con sombra; su borde izquierdo sigue al reproductor
        if (Main.LIGHT) {
            act.cdMapShadow = new Cards.MapShadow(act, true, 20 * act.s, 8 * act.s, act.s);
            act.place(act.board, act.cdMapShadow, act.mapX - 8, act.mapY - 8, act.mapW + 16, act.mapH + 16);
        }
        act.tarjetas.buildAaCard();
        if (act.liveMap != null) {
            act.liveMap.setBleedLeft(compact != null || widgetInset > 0 || widgetInsetR > 0);   // mapa de fondo: se ve bajo las tarjetas
            if (compact != null && !Main.MAP_LIGHT) {
                // The default glass treatment can halve road contrast even on the brightest setting.
                act.liveMap.setBackdrop(act.premBg, act.premBgHolder, 1f);
                // Tint existing raster tiles only. Leave traffic, guidance and position untouched.
                android.graphics.ColorMatrix tint = new android.graphics.ColorMatrix();
                tint.setSaturation(.87f);
                tint.postConcat(new android.graphics.ColorMatrix(new float[]{
                    .98f,0,0,0,-2, 0,1f,0,0,-3, 0,0,1.01f,0,-4, 0,0,0,1,0}));
                act.liveMap.setTone(new android.graphics.ColorMatrixColorFilter(tint));
            }
        }
        Custom.Box mb = cdBoxOf.get("map");
        if (mb != null && act.mapClipView != null && (mb.shape != 0 || mb.r >= 0)) Faro.clipTo(act.mapClipView, mb.shape, (mb.r >= 0 ? mb.r : 20) * act.s, mb.path);
        if (!cdRight && act.navHud != null) cdMapShift.add(act.navHud);
        if (!cdRight && act.camBadgeTv != null) cdMapShift.add(act.camBadgeTv);
        if (act.navLaneBox != null) cdMapShiftHalf.add(act.navLaneBox);
        act.cdPlayerOpen = act.cdPlW > 0 && act.prefs.getBoolean("cards_player_open", true)
            && !(act.centerPager != null && act.centerPager.page() == 1);
        shape("music");
        if (act.cdPlW > 0) buildCardsPlayer(act.cdPlX, cdPlY, act.cdPlW, cdPlH);
        else { act.trackTv = null; act.artistTv = null; act.sourceTv = null; act.timePosTv = null; act.playerArt = null; act.playIc = null; }
        applyCardsInset(act.cdPlayerOpen ? cdInsetOpen : 0, true);
        shape("clock");
        if (act.cdClkW > 0) buildCardsClock(act.cdClkX, act.cdClkY, act.cdClkW, act.cdClkH);
        else {   // sin cuadro de la hora: el reloj sigue andando, pero no se ve
            act.timeTv = act.tv("", 12, Main.TEXT, false);
            act.dateTv = act.tv("", 12, Main.MUTED, false);
            act.cardsClock = true;
        }
        shape("weather");
        if (act.cdWxW > 0) buildCardsWeather(act.cdWxX, act.cdWxY, act.cdWxW, act.cdWxH);
        else act.panelWx = null;
        shape("vehicle");
        if (act.cdMtW > 0) buildCardsMaint(act.cdMtX, act.cdMtY, act.cdMtW, act.cdMtH);
        shapeOff();
        if ("bottom".equals(cdDock)) buildCardsDockRow();
        else if ("box".equals(cdDock)) buildCardsDockBox();
        cdHosts.clear();
        for (int i = 0; i < cdMulti.size(); i++) { float[] r = cdMultiR.get(i); buildMulti(cdMulti.get(i), (int) r[4], r[0], r[1], r[2], r[3]); }
        if (cdFree && cdMapBox != null && act.showMap) buildMulti(cdMapBox, cdMapIdx, act.mapX, act.mapY, act.mapW, act.mapH);
        if(Prem.ix3() && compact!=null)mapToggle();
        if (cdFree && Custom.knob && !act.vertical) buildKnob();
        act.aceite.updateOilBadge();
        renderCardsWx();
        if (cdFree) animateIn(nTop);
    }

    /** 1.12.13: entrada de los cuadros del tema propio (fundido, deslizar o escala), uno tras otro. */
    private long lastAnim;
    void animateIn(int from) {
        String k = Prem.ix3() ? "fade" : Custom.animEnter;
        long now = SystemClock.uptimeMillis();
        if ((!Prem.ix3() && !Custom.loaded) || "none".equals(k) || now - lastAnim < 1500) return;
        lastAnim = now;
        int n = 0;
        for (int i = from; i < act.board.getChildCount(); i++) {
            View v = act.board.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            float a = v.getAlpha();
            v.setAlpha(0f);
            if ("slide".equals(k)) v.setTranslationY(28 * act.s);
            if ("scale".equals(k)) { v.setScaleX(0.9f); v.setScaleY(0.9f); }
            v.animate().alpha(a).translationY(0).scaleX(1f).scaleY(1f).setStartDelay(Math.min(8, n++) * 50L)
                .setDuration(Prem.ix3() ? 240 : Custom.animMs).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    private boolean usedElsewhere(Custom.Box b, String f) {
        Custom.Box o = cdBoxOf.get(f);
        if (o != null && o != b) return true;
        for (Custom.Box m : cdMulti) if (m != b) for (String g : m.fns) if (g.equals(f)) return true;
        return false;
    }

    boolean fnAvail(String f, boolean wx) {
        return ("music".equals(f) && act.showPlayer) || ("weather".equals(f) && wx) || "clock".equals(f) || "vehicle".equals(f) || "youtube".equals(f);
    }

    /** La forma del cuadro de esa función para las tarjetas que se crean ahora (la de siempre si no tiene). */
    void shape(String fn) { styleOf(cdBoxOf.get(fn)); }

    /** Forma, vidrio y sombra (del cuadro o del tema propio) para las tarjetas que se crean ahora. */
    void styleOf(Custom.Box b) {
        Faro.nextShape = b != null ? b.shape : 0;
        Faro.nextPath = b != null ? b.path : null;
        Faro.nextR = b != null ? b.r : -1;
        Faro.nextGlass = b != null ? b.glass : -1;
        Faro.nextSh = Prem.ix3() ? Ix3.shadow : !(Cards.mine() && Custom.loaded) ? null : b != null && b.shSet ? b.sh : Custom.shadow;
    }

    void shapeOff() { Faro.nextShape = 0; Faro.nextPath = null; Faro.nextR = -1; Faro.nextGlass = -1; Faro.nextSh = null; }

    static String fnName(String f) {
        return "youtube".equals(f) ? "YouTube" : I18n.t("music".equals(f) ? "Música" : "clock".equals(f) ? "Reloj" : "weather".equals(f) ? "Clima" : "Vehículo");
    }

    /** El cuadro del mapa con gestos (pasa los toques al mapa salvo en los bordes) y su índice en la lista. */
    Custom.Box cdMapBox;
    int cdMapIdx = -1;
    /** Cuadros con BoxHost, por cada función que tienen (para el asistente: «muestra el clima»). */
    final java.util.Map<String, BoxHost> cdHosts = new java.util.HashMap<String, BoxHost>();

    /** El asistente: mostrar una función en el cuadro que la tiene. */
    boolean showFn(String f) {
        BoxHost h = cdHosts.get(f);
        if (h == null || h.showFn == null) return false;
        h.showFn.show(f);
        return true;
    }

    /** Tema propio: la perilla, encima de todo (también del mapa de fondo). Tocarla hace su acción. */
    private void buildKnob() {
        float W0 = act.auroraUi.premW(), H = act.boardH, d = Custom.knobD * H;
        final Knob k = new Knob(act, Custom.knobColor != 0 ? Custom.knobColor : Main.RED);
        k.setContentDescription(I18n.t(Custom.knobAction.equals("fn:nav") ? "Navegación" : "Acción"));
        k.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            v.animate().cancel();
            v.setScaleX(.9f); v.setScaleY(.9f);
            v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
            runAction(Custom.knobAction);
        }});
        act.place(act.board, k, Custom.knobX * W0 - d / 2, Custom.knobY * H - d / 2, d, d);
    }

    /** La perilla: aro metálico, centro de color con brillo y sombra. */
    static final class Knob extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int color;
        Knob(android.content.Context c, int color) { super(c); this.color = color | 0xFF000000; setClickable(true); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), cx = w / 2, cy = getHeight() / 2, r = Math.min(w, getHeight()) / 2 * .92f;
            p.setShader(new android.graphics.RadialGradient(cx, cy + r * .08f, r * 1.08f, new int[]{0x99000000, 0x00000000},
                new float[]{.8f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy + r * .08f, r * 1.08f, p);
            p.setShader(new android.graphics.SweepGradient(cx, cy, new int[]{0xFFE9ECEF, 0xFF7C8088, 0xFFD5D9DE, 0xFF5D6168, 0xFFE9ECEF}, null));
            c.drawCircle(cx, cy, r, p);
            float ri = r * .82f;
            int dark = android.graphics.Color.rgb(android.graphics.Color.red(color) / 4, android.graphics.Color.green(color) / 4, android.graphics.Color.blue(color) / 4);
            p.setShader(new android.graphics.RadialGradient(cx - ri * .25f, cy - ri * .3f, ri * 1.3f, new int[]{color, dark},
                null, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, ri, p);
            p.setShader(new android.graphics.RadialGradient(cx - ri * .3f, cy - ri * .38f, ri * .55f, new int[]{0x8CFFFFFF, 0x00FFFFFF},
                null, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx - ri * .3f, cy - ri * .38f, ri * .55f, p);
            p.setShader(null);
        }
    }

    /** Acción de un gesto que no es del cuadro: abrir una app, una función de iGARAGE o el asistente. */
    void runAction(String a) {
        if (a.startsWith("app:")) {
            String p = a.substring(4);
            if (p.contains("/")) {
                try {
                    Intent it = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(ComponentName.unflattenFromString(p)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(it);
                } catch (Throwable e) { act.toast("No se pudo abrir esa app"); }
            } else if (!act.launchPkg(p)) act.toast("No se pudo abrir esa app");
        } else if (a.startsWith("fn:")) act.carbonoUi.runFn(a.substring(3));
        else if ("voice".equals(a)) act.voz().toggle();
    }

    private void buildShortcuts(FrameLayout host, float cy, float w, float h) {
        FrameLayout panel = new FrameLayout(act);
        panel.setBackground(new Faro.Card(Main.LIGHT, 8 * act.s, 8 * act.s, act.s));
        act.place(host,panel,0,cy,w+16,h+16);
        float cell = (w - 64) / 2, row = (h - 40) / 2;
        for (int i=0; i<Math.min(4,act.dockCount); i++) {
            LinearLayout item = (LinearLayout)cardsDockItem(i,22,false);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding((int)(9*act.s),0,(int)(6*act.s),0);
            android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_focused},act.round(Main.LIGHT?0xff96caff:0xff135ab3,6));
            bg.addState(new int[]{android.R.attr.state_pressed},act.round(Main.LIGHT?0xff96caff:0xff135ab3,6));
            bg.addState(new int[]{},act.round(Faro.tile(Main.LIGHT),6));
            item.setBackground(bg);
            TextView name = act.tv(act.barra.dockName(i),14,Main.TEXT,false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding((int)(7*act.s),0,0,0);
            item.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            act.place(panel,item,34+(i%2)*(cell+10),23+(i/2)*(row+10),cell,row);
        }
        blueEdge(panel,w,h);
    }
    private void blueEdge(FrameLayout parent,float w,float h) {
        View stripe=new View(act);
        stripe.setBackgroundColor(Prem.ix3() ? Ix3.accent : Custom.accent);
        stripe.setRotation((float)-Math.toDegrees(Math.atan(.044*w/h)));
        act.place(parent,stripe,11+w*.022f,15,4,h-14);
    }

    /**
     * Un cuadro con varias funciones: cada una se arma en el mismo lugar y solo se ve una. Se cambia con las pestañas
     * de arriba (o los puntitos de abajo) y deslizando de lado; recuerda la última por cuadro y orientación.
     */
    void buildMulti(final Custom.Box b, int idx, float x, float y, float w, float h) {
        final boolean isMap = "map".equals(b.fns[0]);
        final java.util.List<String> fns = new java.util.ArrayList<String>();   // las de las pestañas
        boolean wx = act.prefs.getBoolean("weather_on", true);
        if (isMap) fns.add("map");
        else for (String f : b.fns) if (fnAvail(f, wx)) fns.add(f);
        boolean quick = compact != null && !isMap && !act.noDock && act.dockCount > 0;
        boolean ixStack=Prem.ix3() && !isMap && b.fns.length>1;
        if (ixStack) fns.add(0,"search");
        if (quick) fns.add(0,"quick");
        final java.util.List<String> all = new java.util.ArrayList<String>(fns);   // + las que muestra un gesto
        for (String a : b.act.values()) {   // una función que ya está en otro cuadro no se repite
            String f = a.startsWith("show:") ? a.substring(5) : null;
            if (f != null && !all.contains(f) && fnAvail(f, wx) && !usedElsewhere(b, f)) all.add(f);
        }
        final boolean tabs = fns.size() > 1;
        final BoxHost host = new BoxHost(act);
        if(ixStack) leftStack=host;
        act.place(act.board, host, x - 8, y - 8, w + 16, h + 16);
        float strip = !tabs ? 0 : b.swipe ? 16 : quick ? 48 : 36, cy = b.swipe || !tabs ? 0 : strip, ch = h - strip;
        final List<List<View>> pages = new ArrayList<List<View>>();
        FrameLayout saved = act.board;
        styleOf(b);
        for (String f : all) {
            int before = host.getChildCount();
            act.board = host;
            try {
                if ("map".equals(f)) { /* el mapa de verdad queda debajo: esta página no tiene vistas */ }
                else if ("quick".equals(f)) buildShortcuts(host,cy,w,ch);
                else if ("search".equals(f)) Ix3Panel.search(act,host,cy,w,ch);
                else if ("youtube".equals(f)) {
                    YouTubeCard yt = new YouTubeCard(act, b.shape, b.r >= 0 ? b.r * act.s : -1);
                    act.place(host, yt, 0, cy, w + 16, ch + 16);
                } else if ("music".equals(f)) {
                    act.cdPlX = 8; cdPlY = 8 + cy; act.cdPlW = w; cdPlH = ch;
                    act.cdPlayerOpen = true;
                    buildCardsPlayer(8, 8 + cy, w, ch);
                } else if ("clock".equals(f)) buildCardsClock(8, 8 + cy, w, ch);
                else if ("weather".equals(f)) { act.cdWxW = w; act.cdWxH = ch; buildCardsWeather(8, 8 + cy, w, ch); }
                else buildCardsMaint(8, 8 + cy, w, ch);
            } finally { act.board = saved; }
            List<View> pg = new ArrayList<View>();
            for (int i = before; i < host.getChildCount(); i++) pg.add(host.getChildAt(i));
            pages.add(pg);
        }
        shapeOff();
        final LinearLayout bar = new LinearLayout(act);
        bar.setGravity(Gravity.CENTER);
        if (tabs && quick) {
            android.widget.HorizontalScrollView sc = new android.widget.HorizontalScrollView(act);
            sc.setBackground(act.round(Main.LIGHT ? 0xf5e6efff : 0xf5081124,8));
            sc.addView(bar,new FrameLayout.LayoutParams(-2,-1));
            act.place(host,sc,8,8,w,48);
        } else if (tabs) act.place(host, bar, 8, b.swipe ? 8 + ch + 2 : 8, w, b.swipe ? 12 : 30);
        final String key = (Prem.ix3() ? "ix3_" : "") + (quick ? "compact_fn_" : "box_fn_") + (act.vertical ? "v" : "h") + idx;
        final int[] cur = {Math.max(0, all.indexOf(act.prefs.getString(key, "")))};
        final Runnable show = new Runnable() { public void run() {
            for (int k = 0; k < pages.size(); k++) for (View v : pages.get(k)) {
                v.setVisibility(k == cur[0] ? View.VISIBLE : View.GONE);
                if (v instanceof YouTubeCard) ((YouTubeCard) v).setShown(k == cur[0]);
            }
            host.pass = "map".equals(all.get(cur[0]));
            for (int k = 0; k < bar.getChildCount(); k++) {
                View c = bar.getChildAt(k);
                boolean on = k == cur[0];
                if (quick) {
                    c.setSelected(on);
                    if(on) { final View selected=c; c.post(new Runnable(){public void run(){
                        selected.requestRectangleOnScreen(new android.graphics.Rect(0,0,selected.getWidth(),selected.getHeight()),true);
                    }}); }
                }
                if (c instanceof TextView) {
                    ((TextView) c).setTextColor(quick && !Main.LIGHT ? (on ? 0xffffffff : 0xffc9d9f5) : on ? Main.TEXT : Main.MUTED);
                    c.setBackground(on ? act.round(Faro.soft(Main.LIGHT), 15) : null);
                } else c.setBackground(act.round(on ? Main.TEXT : Aurora.a(Main.MUTED, 0.45f), 4));
            }
            act.prefs.edit().putString(key, all.get(cur[0])).apply();
        } };
        for (int k = 0; tabs && k < fns.size(); k++) {
            final int kk = k;
            View c;
            if (b.swipe) {
                c = new View(act);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (8 * act.s), (int) (8 * act.s));
                lp.leftMargin = lp.rightMargin = (int) (5 * act.s);
                bar.addView(c, lp);
            } else {
                TextView t = act.tv("quick".equals(fns.get(k)) ? ("en".equals(I18n.lang) ? "Shortcuts" : I18n.t("Accesos")) : "search".equals(fns.get(k)) ? Ix3Panel.tr("Buscar","Search") : fnName(fns.get(k)), 13, Main.MUTED, true);
                t.setGravity(Gravity.CENTER);
                t.setPadding((int) (12 * act.s), 0, (int) (12 * act.s), 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
                lp.leftMargin = lp.rightMargin = (int) (3 * act.s);
                if (quick) { t.setFocusable(true); t.setMinWidth((int)(48 * act.s)); }
                bar.addView(t, lp);
                c = t;
            }
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cur[0] = kk; show.run(); } });
        }
        // gestos: lo que dice el tema; sin decir nada, deslizar de lado cambia de función si hay más de una
        for (String g : Custom.GESTURES) {
            String a = b.act.get(g);
            if (a == null || "default".equals(a)) a = all.size() > 1 && "swipeLeft".equals(g) ? "next" : all.size() > 1 && "swipeRight".equals(g) ? "prev" : null;
            if (a != null && !"none".equals(a)) host.acts.put(g, a);
        }
        if (ixStack) {
            host.acts.put("swipeUp","next");
            host.acts.put("swipeDown","prev");
        }
        host.showFn = new BoxHost.Show() { public void show(String f) {
            int i = all.indexOf(f);
            if (i < 0) return;
            if(ixStack)restorePanels();
            cur[0] = !ixStack && cur[0] == i && i != 0 ? 0 : i;   // el mismo gesto otra vez vuelve a la primera función
            show.run();
        } };
        host.on = new BoxHost.On() { public void act(String a) {
            int n = pages.size();
            if ("next".equals(a)) { cur[0] = (cur[0] + 1) % n; show.run(); }
            else if ("prev".equals(a)) { cur[0] = (cur[0] + n - 1) % n; show.run(); }
            else if (a.startsWith("show:")) host.showFn.show(a.substring(5));
            else runAction(a);
        } };
        for (String f : all) if (!cdHosts.containsKey(f)) cdHosts.put(f, host);
        show.run();
    }

    /**
     * Marco de un cuadro libre (1.12.13): sus funciones una sobre otra y los gestos del tema (toque, doble toque,
     * mantener y deslizar en las 4 direcciones). Un gesto con acción propia es del cuadro (lo de adentro no lo recibe);
     * los demás siguen llegando a los botones de adentro. Sobre el mapa («pass»), solo los bordes son del cuadro: así
     * el mapa se sigue arrastrando, y deslizar desde un borde hace la acción.
     */
    static final class BoxHost extends FrameLayout {
        interface On { void act(String action); }
        interface Show { void show(String fn); }
        final java.util.Map<String, String> acts = new java.util.HashMap<String, String>();
        On on;
        Show showFn;
        boolean pass;
        private float x0, y0, lastX, lastY;
        private long lastTap;
        private boolean steal, longDone, track;
        private final int slop;
        private final float edge;
        private final Runnable longR = new Runnable() { public void run() { longDone = true; steal = true; fire("longPress"); } };
        private final Runnable tapR = new Runnable() { public void run() { fire("tap"); } };

        BoxHost(Context c) {
            super(c);
            slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
            edge = 28 * c.getResources().getDisplayMetrics().density;
        }

        private boolean own(String g) { return acts.containsKey(g); }
        private void fire(String g) { String a = acts.get(g); if (a != null && on != null) on.act(a); }

        private static String swipe(float dx, float dy) {
            if (Math.abs(dx) > Math.abs(dy) * 1.3f) return dx < 0 ? "swipeLeft" : "swipeRight";
            if (Math.abs(dy) > Math.abs(dx) * 1.3f) return dy < 0 ? "swipeUp" : "swipeDown";
            return null;
        }

        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                x0 = e.getX(); y0 = e.getY(); steal = false; longDone = false;
                boolean atEdge = x0 < edge || y0 < edge || x0 > getWidth() - edge || y0 > getHeight() - edge;
                track = !pass || atEdge;
                if (!track) return false;   // el mapa de abajo recibe el toque
                if (pass || own("tap")) steal = true;
                if (own("longPress")) postDelayed(longR, android.view.ViewConfiguration.getLongPressTimeout());
            } else if (!track) return false;
            float dx = e.getX() - x0, dy = e.getY() - y0;
            boolean moved = Math.abs(dx) > slop || Math.abs(dy) > slop;
            if (a == android.view.MotionEvent.ACTION_MOVE && moved) {
                removeCallbacks(longR);
                String g = swipe(dx, dy);
                if (g != null && own(g) && Math.hypot(dx, dy) > slop * 2) steal = true;
            } else if (a == android.view.MotionEvent.ACTION_UP) {
                removeCallbacks(longR);
                if (!longDone) {
                    String g = Math.hypot(dx, dy) > slop * 3 ? swipe(dx, dy) : null;
                    if (g != null) fire(g);
                    else if (!moved) tap();
                }
            } else if (a == android.view.MotionEvent.ACTION_CANCEL) removeCallbacks(longR);
            super.dispatchTouchEvent(e);
            return true;
        }

        private void tap() {
            long now = SystemClock.uptimeMillis();
            if (own("doubleTap") && now - lastTap < 320 && Math.hypot(x0 - lastX, y0 - lastY) < slop * 4) {
                removeCallbacks(tapR);
                lastTap = 0;
                fire("doubleTap");
                return;
            }
            lastTap = now; lastX = x0; lastY = y0;
            if (own("tap")) { if (own("doubleTap")) postDelayed(tapR, 320); else fire("tap"); }
        }

        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) { return steal; }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) { return true; }
    }

    /** Barra de arriba: Android Auto y CarPlay; el logo al centro; velocidad, Wi-Fi, Bluetooth, temperatura y Ajustes. */
    void buildCardsTop() {
        float W0 = act.auroraUi.premW(), x = "left".equals(cdDock) ? act.cdRailW + 12 : 12;
        float xr = "right".equals(cdDock) ? W0 - act.cdRailW - 12 : W0 - 12, w = xr - x, y = 8;
        act.topSpeedTv = null; act.topOilTv = null; act.topIconName = null; act.weatherBox = null;
        act.topNavPill = null; act.topNavIc = null; act.topNavDistTv = null;
        act.greetTv = act.tv("", 13, Main.MUTED, false);   // no se muestran: la hora y la fecha van en su tarjeta
        // el logo al centro (como la marca de la referencia); en vertical no cabe junto a los botones
        if (!act.vertical && compact == null && !(Prem.ix3() && W0>=960)) {
            LinearLayout logo = new LinearLayout(act);
            logo.setGravity(Gravity.CENTER);
            ImageView li = new ImageView(act);
            li.setImageBitmap(act.asset("logo.png"));
            li.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.addView(li, new LinearLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s)));
            TextView lt = act.tv("", 15, Main.TEXT, true);
            lt.setText("iGARAGE");
            lt.setPadding((int) (8 * act.s), 0, 0, 0);
            logo.addView(lt);
            act.place(act.board, logo, x + w / 2 - 80, y, 160, act.cdTopH);
        }
        LinearLayout proj = new LinearLayout(act);
        proj.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        String cm = act.prefs.getString("conn_buttons", "both");
        act.aaBtnTv = null; act.aaSubTv = null; act.cpSubTv = null;
        if ("both".equals(cm) || "aa".equals(cm)) {
            LinearLayout aa = act.carbonoUi.carbProj("navigation", "Android Auto", true);
            act.aaBtnTv = (TextView) aa.getTag();
            act.aaSubTv = act.aaBtnTv;
            proj.addView(aa, new LinearLayout.LayoutParams(-2, (int) (act.cdTopH * act.s)));
            aa.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.inicioPred.openAndroidAuto(); } });
            aa.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.chooseConnection(null); return true; } });
        }
        if ("both".equals(cm) || "cp".equals(cm)) {
            LinearLayout cp = act.carbonoUi.carbProj("phone_iphone", "CarPlay", false);
            act.cpSubTv = (TextView) cp.getTag();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) (act.cdTopH * act.s));
            lp.leftMargin = (int) (8 * act.s);
            proj.addView(cp, lp);
            cp.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openCarPlay(); } });
            cp.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("carplay", "CarPlay"); return true; } });
        }
        boolean trip=Prem.ix3() && !act.vertical && W0>=960;
        float half=trip?168:88;
        act.place(act.board, proj, x, y, act.vertical ? w * 0.5f : w / 2 - half, act.cdTopH);
        if(trip)Ix3Panel.top(act,W0);

        LinearLayout right = new LinearLayout(act);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.addCarData(right);
        if (act.carSpeed) {
            act.topSpeedTv = act.tv("", 15, Main.TEXT, true);
            act.topSpeedTv.setPadding(0, 0, (int) (10 * act.s), 0);
            right.addView(act.topSpeedTv);
        }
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
            // el toque lo recibe el marco del ícono: el nombre va ahí para el lector de pantalla
            if (act.wifiIc != null) ((View) act.wifiIc.getParent()).setContentDescription("Wi-Fi");
            if (act.btIc != null) ((View) act.btIc.getParent()).setContentDescription("Bluetooth");
        }
        if (act.prefs.getBoolean("weather_on", true)) {
            act.cdTopWx = new LinearLayout(act);
            act.cdTopWx.setGravity(Gravity.CENTER_VERTICAL);
            act.cdTopWx.setPadding((int) (6 * act.s), 0, (int) (4 * act.s), 0);
            act.cdTopWxIc = new Faro.Icon(act, Faro.I_CLOUD, Main.TEXT);
            act.cdTopWx.addView(act.cdTopWxIc, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
            act.cdTopWxTv = act.tv("--°", 15, Main.TEXT, true);
            act.cdTopWxTv.setPadding((int) (6 * act.s), 0, 0, 0);
            act.cdTopWx.addView(act.cdTopWxTv);
            right.addView(act.cdTopWx, new LinearLayout.LayoutParams(-2, (int) (32 * act.s)));
            act.cdTopWx.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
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
        gear.setContentDescription(I18n.t("Ajustes"));
        gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openSettings(); } });
        act.premTopRow = right;
        float rx = act.vertical ? x + w * 0.5f : x + w / 2 + half;
        act.place(act.board, right, rx, y, xr - rx, act.cdTopH);
    }

    /** Un botón de la barra de apps: el ícono (el de la app o el de la función) y, si se quiere, su nombre debajo. */
    View cardsDockItem(final int i, float isz, boolean label) {
        String t = act.barra.dockTarget(i);
        boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
        Drawable appIc = t.startsWith("app:") ? act.barra.appIcon(t.substring(4)) : appStyle ? act.barra.fnAppIcon(t.substring(3)) : null;
        LinearLayout b = new LinearLayout(act);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        View ic;
        float sz = isz;
        if (appIc != null) {
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(appIc);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ic = iv;
            sz = isz * 1.18f;
        } else {
            String id = t.startsWith("fn:") ? t.substring(3) : act.barra.dockDefault(i);
            int icc = Prem.mine() && Custom.loaded && Custom.iconColor != 0 ? Custom.iconColor : Faro.pillIcon(Main.LIGHT);
            if ("apps".equals(id)) ic = new Faro.Icon(act, Faro.I_APPS, icc);
            else {
                ImageView iv = act.icon(act.barra.dockFn(id)[2], isz);
                iv.setColorFilter(icc);
                ic = iv;
            }
        }
        // 1.12.13: estilo de íconos del tema propio: con contorno o con relleno (círculo detrás)
        if (Prem.mine() && Custom.loaded && !"plain".equals(Custom.iconStyle)) {
            int col = Custom.iconColor != 0 ? Custom.iconColor : Main.RED;
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            if ("filled".equals(Custom.iconStyle)) d.setColor(Aurora.a(col, 0.24f));
            else d.setStroke(Math.max(1, (int) (1.6f * act.s)), col);
            int pd = (int) (sz * 0.2f * act.s);
            ic.setBackground(d);
            ic.setPadding(pd, pd, pd, pd);
            sz = sz * 1.4f;
        }
        b.addView(ic, new LinearLayout.LayoutParams((int) (sz * act.s), (int) (sz * act.s)));
        if (label) {
            TextView tl = act.tv(act.barra.dockName(i), 10.5f, Main.MUTED, false);
            tl.setGravity(Gravity.CENTER);
            tl.setPadding((int) (2 * act.s), (int) (5 * act.s), (int) (2 * act.s), 0);
            b.addView(tl, new LinearLayout.LayoutParams(-1, -2));
        }
        if (compact != null) {
            b.setContentDescription(act.barra.dockName(i));
            b.setFocusable(true);
        }
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.runDock(i); } });
        b.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.carbonoUi.dockMenu(i, null); return true; } });
        return b;
    }

    float cardsIconK() {
        int isz = act.prefs.getInt("dock_icon_size", 1);
        return isz <= 0 ? 0.86f : isz == 2 ? 1.15f : isz == 3 ? 1.3f : isz >= 4 ? 1.42f : 1f;
    }

    /** Barra de apps abajo, sin tarjeta: los íconos repartidos a lo ancho con su nombre debajo. */
    void buildCardsDockRow() {
        final int n = act.dockCount;
        boolean label = act.dockLabels && act.cdDockH >= 60;
        float isz = Math.min((label ? 28 : 34) * cardsIconK(), act.cdDockH - (label ? 26 : 12));
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < n; i++) row.addView(cardsDockItem(i, isz, label), new LinearLayout.LayoutParams(0, -1, 1f));
        act.place(act.board, row, act.cdDockX, act.cdDockY, act.cdDockW, act.cdDockH);
    }

    /** Distribución libre: la barra de apps en su cuadro, en fila si es ancho o en columna si es alto. */
    void buildCardsDockBox() {
        final int n = act.dockCount;
        boolean vert = act.cdDockH > act.cdDockW;
        float cell = (vert ? act.cdDockH : act.cdDockW) / Math.max(1, n), thick = vert ? act.cdDockW : act.cdDockH;
        boolean label = act.dockLabels && thick >= 60 && cell >= 60;
        float isz = Math.max(18, Math.min((label ? 28 : 34) * cardsIconK(), Math.min(thick, cell) - (label ? 26 : 12)));
        LinearLayout row = new LinearLayout(act);
        if (compact != null) {
            isz = Math.max(20, 22 * cardsIconK());
            row.setBackgroundColor(Main.LIGHT ? 0xffeef5ff : 0xff03060d);
        }
        row.setOrientation(vert ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        for (int i = 0; i < n; i++)
            row.addView(cardsDockItem(i, isz, label), vert ? new LinearLayout.LayoutParams(-1, 0, 1f) : new LinearLayout.LayoutParams(0, -1, 1f));
        act.place(act.board, row, act.cdDockX, act.cdDockY, act.cdDockW, act.cdDockH);
    }

    /** Barra de apps en una franja a un costado, de arriba abajo (si no caben, se desliza). */
    void buildCardsRail() {
        final int n = act.dockCount;
        View strip = new View(act);
        strip.setBackgroundColor(Cards.rail(Main.LIGHT));
        act.place(act.board, strip, act.cdRailX, 0, act.cdRailW, act.boardH);
        View edge = new View(act);
        edge.setBackgroundColor(Cards.railEdge(Main.LIGHT));
        act.place(act.board, edge, "left".equals(cdDock) ? act.cdRailX + act.cdRailW - 1 : act.cdRailX, 0, 1, act.boardH);
        float avail = act.boardH - 24, item = Math.max(54, Math.min(84, avail / Math.max(1, n)));
        boolean label = act.dockLabels && item >= 62;
        float isz = Math.min((label ? 28 : 32) * cardsIconK(), item - (label ? 30 : 16));
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER);
        for (int i = 0; i < n; i++) list.addView(cardsDockItem(i, isz, label), new LinearLayout.LayoutParams(-1, (int) (item * act.s)));
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(true);
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        if (n * item <= avail) list.setMinimumHeight((int) (avail * act.s));
        act.place(act.board, sv, act.cdRailX, 12, act.cdRailW, avail);
    }

    /** Arriba a la izquierda del mapa: la ciudad y, debajo, el estado del GPS o «Ir a…». Centrar y zoom a la derecha. */
    void buildCardsMapTop(FrameLayout card) {
        FrameLayout box = new FrameLayout(act);
        act.place(card, box, 0, 0, act.mapW, act.mapH);
        LinearLayout blk = new LinearLayout(act);
        blk.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pd = act.round(Main.LIGHT ? 0xF2FFFFFF : 0xEB1C1D21, 14);
        if (Main.LIGHT) pd.setStroke(Math.max(1, (int) act.s), 0x14000000);
        blk.setBackground(pd);
        blk.setPadding((int) (12 * act.s), 0, (int) (12 * act.s), 0);
        act.faroPillIc = new Faro.Icon(act, Faro.I_SEARCH, Main.TEXT);
        blk.addView(act.faroPillIc, new LinearLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s)));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (10 * act.s), 0, 0, 0);
        act.cdCityTv = act.tv("Mapa", 16, Main.TEXT, true);
        col.addView(act.cdCityTv);
        act.faroPillTv = act.tv("", 12, Main.MUTED, false);
        act.faroPillTv.setPadding(0, (int) (3 * act.s), 0, 0);
        col.addView(act.faroPillTv);
        blk.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        float bw = Math.min(250, Math.max(150, act.mapW - cdInsetOpen - (cdFree ? widgetInset + widgetInsetR : 0) - 12 - 12 - 40 - 12));
        act.place(box, blk, 12, 12, bw, 52);
        if (!cdRight) cdMapShift.add(blk);
        blk.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (act.liveMap == null || !act.liveMap.hasFix()) { act.tarjetas.fixGps(); return; }
            if ("internal".equals(act.prefs.getString("nav_app", null))) act.carbonoUi.openNavSearch(); else act.carbonoUi.openNavApp();
        }});
        blk.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("nav_app", "Navegación"); return true; } });
        int btnBg = Main.LIGHT ? 0xF2FFFFFF : 0xEB1C1D21;
        FrameLayout loc = act.faroUi.faroIconBtn(Faro.I_LOCATE, 40, 19, btnBg);
        loc.setContentDescription(I18n.t("Zoom automático"));
        act.place(box, loc, act.mapW - widgetInsetR - 12 - 40, 12, 40, 40);
        loc.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.autoZoom(); } });
        LinearLayout zc = new LinearLayout(act);
        zc.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable zd = act.round(btnBg, 12);
        if (Main.LIGHT) zd.setStroke(Math.max(1, (int) act.s), 0x14000000);
        zc.setBackground(zd);
        FrameLayout zin = act.faroUi.faroIconBtn(Faro.I_PLUS, 40, 18, 0), zout = act.faroUi.faroIconBtn(Faro.I_MINUS, 40, 18, 0);
        zin.setContentDescription(I18n.t("Acercar")); zout.setContentDescription(I18n.t("Alejar"));
        zc.addView(zin, new LinearLayout.LayoutParams((int) (40 * act.s), (int) (42 * act.s)));
        zc.addView(zout, new LinearLayout.LayoutParams((int) (40 * act.s), (int) (42 * act.s)));
        act.place(box, zc, act.mapW - widgetInsetR - 12 - 40, 60, 40, 84);
        zin.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.zoomBy(1); } });
        zout.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.zoomBy(-1); } });
        if (act.mapH < 200) zc.setVisibility(View.GONE);
        if (cdRight) { cdMapShift.add(loc); cdMapShift.add(zc); }   // el reproductor tapa la derecha: se corren con él
        act.mapTagTv = act.tv("", 13, Main.TEXT, true);   // no se muestra: el estado del GPS va debajo de la ciudad
        act.navSearchBtn = null;
        act.mapTagBox = box;
    }

    /** Cuánto del mapa tapa el reproductor (en unidades del lienzo): el mapa, su sombra y lo que va encima. */
    void applyCardsInset(float v, boolean fin) {
        cdInsetNow = v;
        if (cdFree && !expanded) v += widgetInset;
        if (act.liveMap != null) {
            act.liveMap.setLeftInset(cdRight ? 0 : v * act.s);
            act.liveMap.setRightInset(((cdRight ? v : 0) + (cdFree && !expanded ? widgetInsetR : 0)) * act.s);
        }
        if (act.cdMapShadow != null) act.cdMapShadow.setInset(v * act.s, cdRight);
        float t = cdRight ? -v : v;
        for (View x : cdMapShift) x.setTranslationX(t * act.s);
        for (View x : cdMapShiftHalf) x.setTranslationX(t * act.s / 2);
        if (fin && act.navHud != null && act.navHud.getLayoutParams() != null) {
            act.navHud.getLayoutParams().width = (int) ((act.mapW - v - (cdFree && !expanded ? widgetInsetR : 0) - 24) * act.s);
            act.navHud.requestLayout();
        }
    }

    /** Mostrar o esconder el reproductor (open), con la animación del mapa. No guarda la preferencia. */
    void setCardsPlayer(final boolean open, boolean animate) {
        if (act.cdPlayerOuter == null) return;
        act.cdPlayerOpen = open;
        final View outer = act.cdPlayerOuter, tab = act.cdPlayerTab;
        final float hideX = cdHideX(), to = open ? cdInsetOpen : 0, from = cdInsetNow;
        if (act.cdAnim != null) { act.cdAnim.cancel(); act.cdAnim = null; }
        if (tab != null) {
            tab.animate().cancel();
            if (open) {
                tab.animate().alpha(0f).setStartDelay(0).setDuration(animate ? AuroraUi.dur(120) : 0).withEndAction(new Runnable() { public void run() { tab.setVisibility(View.GONE); } });
            } else {
                tab.setVisibility(View.VISIBLE);
                tab.animate().alpha(1f).setStartDelay(animate ? AuroraUi.dur(160) : 0).setDuration(animate ? AuroraUi.dur(180) : 0);
            }
        }
        if (!animate) {
            outer.setTranslationX(open ? 0 : hideX);
            applyCardsInset(to, true);
            return;
        }
        final float tx0 = outer.getTranslationX(), tx1 = open ? 0 : hideX;
        final android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(AuroraUi.dur(280));
        a.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator va) {
                float f = (Float) va.getAnimatedValue();
                outer.setTranslationX(tx0 + (tx1 - tx0) * f);
                applyCardsInset(from + (to - from) * f, false);
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator an) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (cancelled) return;
                outer.setTranslationX(tx1);
                applyCardsInset(to, true);
                if (act.cdAnim == a) act.cdAnim = null;
            }
        });
        act.cdAnim = a;
        a.start();
    }

    /** Hasta dónde se corre el reproductor al esconderse: hacia su borde (izquierdo, o derecho desde la 2.42). */
    float cdHideX() { return (cdRight ? 1 : -1) * (act.cdPlW + 24) * act.s; }

    /** El usuario lo pide (deslizar, la flechita o la pestaña): se recuerda para la próxima vez. */
    void userCardsPlayer(boolean open) {
        act.prefs.edit().putBoolean("cards_player_open", open).apply();
        setCardsPlayer(open, true);
    }

    /**
     * Reproductor alto: la carátula grande, el volumen, anterior / reproducir / siguiente, la línea de tiempo con los
     * minutos, y el artista, la canción y la fuente. Se esconde deslizándolo hacia la izquierda; sigue sonando y
     * conserva la carátula (solo se corre fuera de la vista).
     */
    private void moveControl(View view,float x,float y,float w,float h,String label) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int)(w*act.s),(int)(h*act.s));
        lp.gravity = Gravity.TOP|Gravity.LEFT;
        lp.leftMargin = (int)(x*act.s); lp.topMargin = (int)(y*act.s);
        view.setLayoutParams(lp);
        if (label!=null) { view.setContentDescription(I18n.t(label)); view.setFocusable(true); }
    }
    void buildCardsPlayer(float x, float y, float w, float hh) {
        float m = 8;
        FrameLayout clip;
        if(Prem.ix3() && compact!=null) {
            BoxHost swipe=new BoxHost(act);
            swipe.acts.put("swipeUp","next");swipe.acts.put("swipeDown","prev");
            swipe.on=action->{if(leftStack!=null && leftStack.on!=null) leftStack.on.act(action);};
            clip=swipe;
            playerClip=clip;
        } else clip = new FrameLayout(act);   // recorta el reproductor mientras se va hacia la izquierda
        act.place(act.board, clip, x - m, y - m, w + 2 * m, hh + 2 * m);
        final FrameLayout outer = new FrameLayout(act);
        outer.setBackground(new Faro.Card(Main.LIGHT, 18 * act.s, m * act.s, act.s));
        act.place(clip, outer, 0, 0, w + 2 * m, hh + 2 * m);
        final FrameLayout cardClip = new Faro.Clip(act);
        act.place(outer, cardClip, m, m, w, hh);
        if (Faro.nextShape != 0 || Faro.nextR >= 0) Faro.clipTo(cardClip, Faro.nextShape, (Faro.nextR >= 0 ? Faro.nextR : 18) * act.s);
        // medidas: lo de abajo es fijo y la carátula toma lo que queda (hasta el ancho de la tarjeta)
        float volH = 30, ctlH = 56, tlH = 30, artH = 18 * Main.FONT, titH = 26 * Main.FONT, srcH = 16 * Main.FONT;
        float fixed = volH + ctlH + tlH + artH + 2 + titH + 2 + srcH;
        // contenido dentro de la forma y, si la tarjeta es baja, armado más alto y achicado para que entre entero
        float[] vwh = new float[2];
        final FrameLayout card = compact != null ? cardClip : Faro.fitBody(cardClip, Faro.nextShape, Faro.nextPath, w, hh, act.s, 44 + 16 + 60 + fixed + 4 * 8, vwh);
        final float cw = compact != null ? w : vwh[0], cH = compact != null ? hh : vwh[1];
        act.cdPlayerOuter = outer;
        float p = 18;
        // flechita para esconderlo
        FrameLayout hide = new FrameLayout(act);
        ImageView hic = act.icon("chevron_right", 20);
        hic.setColorFilter(Main.MUTED);
        if (!cdRight) hic.setRotation(180);   // apunta hacia el borde por donde se va
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s));
        hlp.gravity = Gravity.CENTER;
        hide.addView(hic, hlp);
        hide.setBackground(act.round(Faro.soft(Main.LIGHT), 14));
        act.place(card, hide, cdRight ? 10 : cw - 10 - 32, 10, 32, 32);
        hide.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { userCardsPlayer(false); } });
        float top0 = 44, bottom0 = cH - 16, gaps = 4;
        float a = Math.min(cw - 2 * 30, bottom0 - top0 - fixed - gaps * 8);
        a = Math.max(60, a);
        float g = Math.max(8, Math.min(22, (bottom0 - top0 - fixed - a) / gaps));
        float total = a + fixed + g * gaps, yy = top0 + Math.max(0, (bottom0 - top0 - total) / 2);
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        act.playerArt.setTile(Main.LIGHT ? 0x12000000 : 0x1CFFFFFF);
        act.place(card, act.playerArt, (cw - a) / 2, yy, a, a);
        yy += a + g;
        // volumen: − (parlante y %) +
        LinearLayout vol = new LinearLayout(act);
        vol.setGravity(Gravity.CENTER);
        FrameLayout vdn = new FrameLayout(act), vup = new FrameLayout(act);
        for (int k = 0; k < 2; k++) {
            FrameLayout f = k == 0 ? vdn : vup;
            ImageView ch = act.icon("chevron_right", 18);
            ch.setColorFilter(Main.MUTED);
            if (k == 0) ch.setRotation(180);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s));
            lp.gravity = Gravity.CENTER;
            f.addView(ch, lp);
        }
        vol.addView(vdn, new LinearLayout.LayoutParams((int) (44 * act.s), (int) (volH * act.s)));
        Cards.Speaker spk = new Cards.Speaker(act, Main.MUTED);
        vol.addView(spk, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
        act.cdVolTv = act.tv("", 12, Main.MUTED, true);
        act.cdVolTv.setPadding((int) (6 * act.s), 0, 0, 0);
        act.cdVolTv.setMinWidth((int) (40 * act.s));
        vol.addView(act.cdVolTv);
        vol.addView(vup, new LinearLayout.LayoutParams((int) (44 * act.s), (int) (volH * act.s)));
        act.place(card, vol, 10, yy, cw - 20, volH);
        vdn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cardsVolume(-1); } });
        vup.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cardsVolume(1); } });
        updateCardsVol();
        yy += volH + g;
        // anterior · reproducir/pausa · siguiente
        FrameLayout prev = act.faroUi.faroIconBtn(Faro.I_PREV, 48, 26, 0), next = act.faroUi.faroIconBtn(Faro.I_NEXT, 48, 26, 0);
        FrameLayout play = new FrameLayout(act);
        act.playIc = new ImageView(act);
        act.playIc.setImageBitmap(act.asset("ic/play_arrow.png"));
        act.playIc.setColorFilter(Main.TEXT);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int) (40 * act.s), (int) (40 * act.s));
        plp.gravity = Gravity.CENTER;
        play.addView(act.playIc, plp);
        float sp = Math.min(34, (cw - 2 * p - 3 * 52) / 2);
        float cx = cw / 2;
        act.place(card, prev, cx - 26 - sp - 48, yy + (ctlH - 48) / 2, 48, 48);
        act.place(card, play, cx - 28, yy, 56, ctlH);
        act.place(card, next, cx + 26 + sp, yy + (ctlH - 48) / 2, 48, 48);
        final View.OnClickListener goPrev = act.mediaClick(KeyEvent.KEYCODE_MEDIA_PREVIOUS), goNext = act.mediaClick(KeyEvent.KEYCODE_MEDIA_NEXT);
        prev.setOnClickListener(goPrev);
        play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        next.setOnClickListener(goNext);
        yy += ctlH + g;
        // línea de tiempo con el minuto actual y la duración
        act.cdPosTv = act.tv("", 11, Main.MUTED, false);
        act.place(card, act.cdPosTv, p, yy + 9, 48, 14);
        act.cdDurTv = act.tv("", 11, Main.MUTED, false);
        act.cdDurTv.setGravity(Gravity.RIGHT);
        act.place(card, act.cdDurTv, cw - p - 48, yy + 9, 48, 14);
        act.faroBar = new Faro.Timeline(act, act.s, Faro.track(Main.LIGHT), Main.RED);
        act.place(card, act.faroBar, p + 42, yy + 7, cw - 2 * p - 84, 18);
        act.timePosTv = act.tv("", 11, Main.MUTED, false);   // no se muestra: van separados a los lados de la línea
        yy += tlH + g;
        act.artistTv = act.tv("Radio, Bluetooth o USB", 14, Main.MUTED, false);
        act.artistTv.setGravity(Gravity.CENTER_HORIZONTAL);
        act.place(card, act.artistTv, p, yy, cw - 2 * p, artH);
        yy += artH + 2;
        act.trackTv = act.tv("Nada sonando", 20, Main.TEXT, true);
        act.trackTv.setGravity(Gravity.CENTER_HORIZONTAL);
        act.place(card, act.trackTv, p, yy, cw - 2 * p, titH);
        yy += titH + 2;
        act.sourceTv = act.tv("", 11, Main.SOFT, true);
        act.sourceTv.setGravity(Gravity.CENTER_HORIZONTAL);
        act.sourceTv.setAlpha(0.7f);
        act.place(card, act.sourceTv, p, yy, cw - 2 * p, srcH);
        if (compact != null) {
            blueEdge(outer,w,hh);
            for (TextView tv : new TextView[]{act.trackTv,act.artistTv,act.sourceTv}) {
                tv.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
                tv.setSingleLine(true);
                tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            moveControl(act.trackTv,32,11,w-176,30,null);
            moveControl(act.artistTv,32,41,w-176,23,null);
            moveControl(act.sourceTv,32,64,w-176,20,null);
            moveControl(act.playerArt,w-141,14,68,68,null);
            moveControl(hide,w-70,19,48,48,"Ocultar reproductor");
            moveControl(act.cdPosTv,30,89,43,22,null);
            moveControl(act.faroBar,75,90,w-150,20,null);
            moveControl(act.cdDurTv,w-72,89,43,22,null);
            float buttons = hh-70;
            moveControl(prev,27,buttons,48,52,"Anterior");
            moveControl(play,76,buttons,52,52,"Reproducir o pausar");
            moveControl(next,129,buttons,48,52,"Siguiente");
            moveControl(vol,178,buttons,w-200,52,null);
            for (View v:new View[]{vdn,vup}) {
                v.setLayoutParams(new LinearLayout.LayoutParams((int)(48*act.s),(int)(48*act.s)));
                v.setFocusable(true);
            }
            vdn.setContentDescription(I18n.t("Bajar volumen"));
            vup.setContentDescription(I18n.t("Subir volumen"));
            cardClip.setContentDescription(I18n.t("Música"));
            cardClip.setFocusable(true);
        }
        // deslizar hacia la izquierda lo esconde; tocar abre la app de música; presión larga = diagnóstico
        cardClip.setOnTouchListener(new View.OnTouchListener() {
            float x0t, y0t;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0t = e.getX(); y0t = e.getY(); return false; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return false;
                float dx = e.getX() - x0t, dy = e.getY() - y0t;
                if (cdRight) dx = -dx;   // a la derecha se esconde deslizándolo hacia la derecha
                if (dx > -50 * act.s || Math.abs(dx) < 2 * Math.abs(dy)) return false;
                MotionEvent c = MotionEvent.obtain(e);
                c.setAction(MotionEvent.ACTION_CANCEL);
                v.onTouchEvent(c);
                c.recycle();
                userCardsPlayer(false);
                return true;
            }
        });
        cardClip.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.showPlayerDiag(); return true; } });
        cardClip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.openMusicApp(); } });
        // pestaña en el borde izquierdo del mapa para volver a sacarlo (tocarla o deslizarla hacia la derecha)
        FrameLayout tab = new FrameLayout(act);
        GradientDrawable td = act.round(Main.LIGHT ? 0xF2FFFFFF : 0xEB25262A, 12);
        td.setStroke(Math.max(1, (int) act.s), Main.LIGHT ? 0x14000000 : 0x1AFFFFFF);
        tab.setBackground(td);
        ImageView tic = act.icon("chevron_right", 20);
        tic.setColorFilter(Main.TEXT);
        if (cdRight) tic.setRotation(180);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s));
        tlp.gravity = Gravity.CENTER;
        tab.addView(tic, tlp);
        ImageView note = act.icon("music_note", 14);
        note.setColorFilter(Main.RED);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams((int) (14 * act.s), (int) (14 * act.s));
        nlp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        nlp.topMargin = (int) (10 * act.s);
        tab.addView(note, nlp);
        act.place(act.board, tab, cdRight ? x + w - 8 - 30 : x + 8, y + hh / 2 - 40, 30, 80);
        act.cdPlayerTab = tab;
        tab.setOnTouchListener(new View.OnTouchListener() {
            float x0t;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0t = e.getRawX(); return true; }
                if (e.getActionMasked() == MotionEvent.ACTION_UP) userCardsPlayer(true);
                return true;
            }
        });
        if (compact != null) {
            moveControl(tab,x+8,y+hh/2-40,48,80,"Mostrar reproductor");
        }
        outer.setTranslationX(act.cdPlayerOpen ? 0 : cdHideX());
        tab.setAlpha(act.cdPlayerOpen ? 0f : 1f);
        tab.setVisibility(act.cdPlayerOpen ? View.GONE : View.VISIBLE);
        act.exportarBt.renderTrack();
    }

    void cardsVolume(int dir) {
        try {
            AudioManager am = (AudioManager) act.getSystemService(act.AUDIO_SERVICE);
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        } catch (Throwable ignored) { Guard.soft(ignored); }
        updateCardsVol();
    }

    void updateCardsVol() {
        if (act.cdVolTv == null) return;
        try {
            AudioManager am = (AudioManager) act.getSystemService(act.AUDIO_SERVICE);
            int mx = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            act.cdVolTv.setText(I18n.integer(Math.round(100f * am.getStreamVolume(AudioManager.STREAM_MUSIC) / mx)) + "%");
        } catch (Throwable e) { act.cdVolTv.setText(""); }
    }

    /** La hora en grande (casi toda la tarjeta) y la fecha debajo. */
    void buildCardsClock(float x, float y, float w, float hh) {
        FrameLayout card = act.faroUi.faroCard(x, y, w, hh);
        float p = 20, dateH = 20;
        float em = Math.min((w - 2 * p) / 2.75f, (hh - 2 * p + 4 - dateH - 6) / 1.0f);
        em = Math.max(28, em);
        act.timeTv = act.tv("", 1, Main.TEXT, false);
        act.timeTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, em * act.s);   // sin el tamaño de letra de Apariencia: ya llena la tarjeta
        act.timeTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        act.timeTv.setEllipsize(null);
        float block = em * 1.02f + 6 + dateH, y0 = Math.max(10, (hh - block) / 2);
        act.place(card, act.timeTv, p - em * 0.04f, y0, w - 2 * p + em * 0.08f, em * 1.1f);
        act.dateTv = act.tv("", 15, Main.MUTED, false);
        Main.fitText(act.dateTv, 0.6f);
        act.place(card, act.dateTv, p, y0 + em * 1.02f + 6, w - 2 * p, dateH);
        act.cardsClock = true;
    }

    /** Clima: el día, la temperatura y el estado a la izquierda; el ícono y los próximos días a la derecha. */
    void buildCardsWeather(float x, float y, float w, float hh) {
        FrameLayout card = act.faroUi.faroCard(x, y, w, hh);
        float p = 16, colW = Math.min(170, w * 0.47f), lw = w - colW - p;
        float tSize = Math.min(46, Math.max(30, hh * 0.27f));
        float block = 18 + 4 + tSize * 1.05f + 4 + 16, y0 = Math.max(p - 4, (hh - block) / 2);
        act.cdWxDay = act.tv("", 14, Main.MUTED, false);
        act.place(card, act.cdWxDay, p, y0, lw - p, 18);
        act.cdWxTemp = act.tv("--°", tSize, Main.TEXT, false);
        act.cdWxTemp.setTextSize(TypedValue.COMPLEX_UNIT_PX, tSize * act.s);   // ya es grande: sin el tamaño de letra de Apariencia
        act.cdWxTemp.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        act.place(card, act.cdWxTemp, p - 2, y0 + 22, lw - p, tSize * 1.1f);
        act.cdWxDesc = act.tv("", 12, Main.MUTED, false);
        act.place(card, act.cdWxDesc, p, y0 + 22 + tSize * 1.05f + 4, lw - p, 16);
        float rx = w - colW - p + 6, is = Math.min(44, hh * 0.28f);
        act.cdWxIc = new Faro.Icon(act, Faro.I_CLOUD, Main.TEXT);
        act.cdWxIc.setStroke(1.35f);
        act.place(card, act.cdWxIc, rx, p - 2, is, is);
        act.cdWxDays = new LinearLayout(act);
        act.cdWxDays.setOrientation(LinearLayout.VERTICAL);
        cdWxDaysW = colW - 6;
        cdWxDaysH = hh - (p - 2 + is + 8) - p + 4;
        act.place(card, act.cdWxDays, rx, p - 2 + is + 8, cdWxDaysW, cdWxDaysH);
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
    }

    void renderCardsWx() {
        if (!(act.premium && Prem.cards())) return;
        Weather.Now n = act.weatherNow;
        if (act.cdTopWxTv != null) {
            act.cdTopWxTv.setText(n != null ? act.tarjetas.deg(n.temp) : "--°");
            act.cdTopWxIc.set(n != null ? Faro.weatherIcon(n.code, n.day) : Faro.I_CLOUD);
        }
        if (act.cdCityTv != null) act.cdCityTv.setText(n != null && n.city != null && n.city.length() > 0 ? n.city : I18n.t("Mapa"));
        if (act.cdWxIc == null) return;
        String today = I18n.sdf("EEEE").format(new Date());
        act.cdWxDay.setText(today.substring(0, 1).toUpperCase(I18n.loc) + today.substring(1));
        act.cdWxDays.removeAllViews();
        if (n == null) {
            act.cdWxTemp.setText("--°");
            act.cdWxDesc.setText(I18n.t(Double.isNaN(act.wLat) ? "Esperando la ubicación…" : "Cargando…"));
            act.cdWxIc.set(Faro.I_CLOUD);
            return;
        }
        act.cdWxTemp.setText(act.tarjetas.deg(n.temp));
        act.cdWxDesc.setText(I18n.t(Weather.describe(n.code))
            + (n.humidity >= 0 ? " · " + I18n.t("humedad") + " " + I18n.integer(n.humidity) + "%" : ""));
        act.cdWxIc.set(Faro.weatherIcon(n.code, n.day));
        int rows = Math.max(1, Math.min(4, (int) (cdWxDaysH / 19)));
        boolean longNames = cdWxDaysW >= 150;
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String todayIso = in.format(new Date());
        int shown = 0;
        for (int i = 0; i < n.days.size() && shown < rows; i++) {
            Weather.Day d = n.days.get(i);
            // solo los días que vienen (el pronóstico guardado o un huso distinto pueden traer hoy o ayer primero)
            if (d.date == null || d.date.compareTo(todayIso) <= 0) continue;
            shown++;
            String name;
            try {
                name = I18n.sdf(longNames ? "EEEE" : "EEE").format(in.parse(d.date));
                name = name.substring(0, 1).toUpperCase(I18n.loc) + name.substring(1);
            } catch (Throwable e) { name = d.date; }
            LinearLayout r = new LinearLayout(act);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView nt = act.tv("", 12, Main.MUTED, false);
            nt.setText(name);
            nt.setPadding(0, 0, (int) (8 * act.s), 0);
            r.addView(nt, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView hi = act.tv("", 12, Main.TEXT, true);
            hi.setText(act.tarjetas.deg(d.hi));
            r.addView(hi);
            TextView lo = act.tv("", 12, Main.MUTED, false);
            lo.setText(act.tarjetas.deg(d.lo));
            lo.setGravity(Gravity.RIGHT);
            lo.setMinWidth((int) (34 * act.s));
            r.addView(lo);
            act.cdWxDays.addView(r, new LinearLayout.LayoutParams(-1, (int) (19 * act.s)));
        }
    }

    /** El próximo mantenimiento y tres casillas para accesos directos a apps (con «+» mientras estén vacías). */
    void buildCardsMaint(float x, float y, float w, float hh) {
        FrameLayout card = act.faroUi.faroCard(x, y, w, hh);
        act.cdMaintBox = card;
        cdMaintW = w;
        cdMaintH = hh;
        renderCardsMaint();
    }

    void renderCardsMaint() {
        final FrameLayout card = act.cdMaintBox;
        if (card == null) return;
        card.removeAllViews();
        float w = cdMaintW, hh = cdMaintH, p = 14, gap = 10;
        // horizontal: el mantenimiento arriba y las casillas abajo; vertical (tarjeta ancha): lado a lado
        boolean wide = w >= 2.6f * hh;
        float mx, my, mw, mh, sx, sy, sw, sh;
        if (wide) {
            mw = (w - 2 * p - gap) * 0.5f; mh = hh - 2 * p; mx = p; my = p;
            sx = p + mw + gap; sy = p; sw = w - p - sx; sh = hh - 2 * p;
        } else {
            sh = Math.max(40, Math.min(58, (hh - 2 * p - gap) * 0.47f));
            mx = p; my = p; mw = w - 2 * p; mh = hh - 2 * p - gap - sh;
            sx = p; sy = hh - p - sh; sw = w - 2 * p;
        }
        // el mantenimiento más cercano (aceite o los de Ajustes → Mantenimientos)
        final List<org.json.JSONObject> l = act.mant.maint();
        double best = Double.MAX_VALUE;
        int idx0 = -2;
        if (act.aceite.oilOn()) { best = (act.aceite.oilNextKm() - act.aceite.odoKm()) / Math.max(1, act.prefs.getFloat("oil_interval_km", 5000)); idx0 = -1; }
        for (int i = 0; i < l.size(); i++) {
            double f = act.mant.taskFrac(l.get(i));
            if (f < best) { best = f; idx0 = i; }
        }
        final int idx = idx0;
        FrameLayout item = new FrameLayout(act);
        act.place(card, item, mx, my, mw, mh);
        float ts = Math.min(40, mh);
        FrameLayout tile = new FrameLayout(act);
        tile.setBackground(act.round(Faro.tile(Main.LIGHT), ts * 0.3f));
        act.place(item, tile, 0, (mh - ts) / 2, ts, ts);
        float tx = ts + 12, tw = mw - tx;
        if (idx == -2) {
            ImageView iv = act.icon("build", ts * 0.52f);
            iv.setColorFilter(Main.MUTED);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams((int) (ts * 0.52f * act.s), (int) (ts * 0.52f * act.s));
            ilp.gravity = Gravity.CENTER;
            tile.addView(iv, ilp);
            TextView t1 = act.tv("Sin mantenimientos programados", 13, Main.TEXT, true);
            act.place(item, t1, tx, mh / 2 - 19 * Main.FONT, tw, 18 * Main.FONT);
            TextView t2 = act.tv("Toca para agregar uno", 12, Main.RED, true);
            act.place(item, t2, tx, mh / 2 + 2, tw, 16 * Main.FONT);
            item.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(Main.C_MAINT); } });
        } else {
            String name, left, ic;
            if (idx < 0) {
                float lk = act.aceite.oilNextKm() - act.aceite.odoKm();
                name = I18n.t("Cambio de aceite");
                left = Math.round(act.aceite.toUnit(lk)) <= 0 ? I18n.t("¡Ya toca!") : act.aceite.fmtDist(lk);
                ic = "water_drop";
            } else {
                org.json.JSONObject o = l.get(idx);
                name = act.mant.taskName(o);
                left = best <= 0 ? I18n.t("¡Ya toca!") : act.mant.taskLeftText(o);
                ic = act.mant.taskIcon(o);
            }
            int uc = Faro.urgency(best, Main.LIGHT);
            ImageView iv = act.icon(ic, ts * 0.52f);
            iv.setColorFilter(Main.TEXT);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams((int) (ts * 0.52f * act.s), (int) (ts * 0.52f * act.s));
            ilp.gravity = Gravity.CENTER;
            tile.addView(iv, ilp);
            float nH = 18 * Main.FONT, lH = 16 * Main.FONT, labH = 14 * Main.FONT;
            boolean bar = mh >= nH + lH + 14;
            boolean withLab = mh >= nH + lH + (bar ? 14 : 2) + labH + 6;
            float block = (withLab ? labH + 4 : 0) + nH + 2 + lH + (bar ? 10 : 0);
            float ty = (mh - block) / 2;
            if (withLab) {
                TextView lab = act.tv("Próximo mantenimiento", 11, Main.MUTED, false);
                act.place(item, lab, tx, ty, tw, labH);
                ty += labH + 4;
            }
            TextView nt = act.tv("", 14, Main.TEXT, true);
            nt.setText(name);
            act.place(item, nt, tx, ty, tw, nH);
            TextView lt = act.tv("", 12, best < 0.15 ? uc : Main.MUTED, best < 0.15);
            lt.setText(left);
            act.place(item, lt, tx, ty + nH + 2, tw, lH);
            if (bar) {
                float by = ty + nH + 2 + lH + 6;
                View bg = new View(act);
                bg.setBackground(act.round(Faro.track(Main.LIGHT), 2));
                act.place(item, bg, tx, by, tw, 4);
                View fg = new View(act);
                fg.setBackground(act.round(uc, 2));
                act.place(item, fg, tx, by, tw * (float) Math.max(0.04, Math.min(1, best)), 4);
            }
            item.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (idx < 0) act.aceite.oilMenu(); else act.mant.taskMenu(idx); } });
        }
        // los tres accesos
        float cw = (sw - 2 * gap) / 3;
        for (int k = 0; k < 3; k++) {
            final int slot = k;
            final String comp = act.prefs.getString("cards_app_" + k, null);
            Drawable d = null;
            if (comp != null) {
                ComponentName cn = ComponentName.unflattenFromString(comp);
                if (cn != null && act.installed(cn.getPackageName())) d = act.barra.appIcon(comp);
            }
            FrameLayout c = new FrameLayout(act);
            GradientDrawable bd = act.round(Faro.tile(Main.LIGHT), 14);
            if (Main.LIGHT) bd.setStroke(Math.max(1, (int) act.s), 0x0F000000);
            c.setBackground(bd);
            act.place(card, c, sx + k * (cw + gap), sy, cw, sh);
            float isz = Math.min(cw, sh) * (d != null ? 0.62f : 0.42f);
            View iv;
            if (d != null) {
                ImageView im = new ImageView(act);
                im.setImageDrawable(d);
                im.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv = im;
            } else {
                Faro.Icon pl = new Faro.Icon(act, Faro.I_PLUS, Main.MUTED);
                iv = pl;
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (isz * act.s), (int) (isz * act.s));
            lp.gravity = Gravity.CENTER;
            c.addView(iv, lp);
            if (d != null) {
                c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.launchComponent(comp); } });
                c.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { cardsSlotMenu(slot); return true; } });
            } else {
                c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pickCardsSlot(slot); } });
            }
        }
    }

    /** Elegir la app de una casilla (el selector de apps de siempre). */
    void pickCardsSlot(final int slot) {
        act.carbonoUi.pickApp(I18n.t("Acceso directo"), null, null, true, new Main.TargetCb() { public void on(String target) {
            if (target == null || !target.startsWith("app:")) return;
            act.prefs.edit().putString("cards_app_" + slot, target.substring(4)).apply();
            renderCardsMaint();
        }});
    }

    void cardsSlotMenu(final int slot) {
        new TB(act, Main.dlg())
            .setTitle(act.labelOf(act.prefs.getString("cards_app_" + slot, "")))
            .setItems(new CharSequence[]{"Cambiar la app", "Quitar el acceso"}, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (w == 0) pickCardsSlot(slot);
                    else { act.prefs.edit().remove("cards_app_" + slot).apply(); renderCardsMaint(); }
                }
            })
            .show();
    }
}
