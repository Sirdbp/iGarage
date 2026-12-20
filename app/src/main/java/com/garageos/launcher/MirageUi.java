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
final class MirageUi {
    final Main act;

    MirageUi(Main act) { this.act = act; }

    float mgWinX, mgWinY, mgWinW, mgWinH, mgColX, mgColW, mgTopH, mgMidY, mgMidH, mgDockH, mgBotY, mgBotH;
    static final float MG_M = 16, MG_GAP = 16, MG_PAD = 10, MG_NAV = 36, MG_NAVGAP = 8, MG_R = 28;

    String mirageShape() {
        LinkServer srv = LinkServer.get();
        if (srv == null || srv.state != LinkServer.CONNECTED) return "i";
        return srv.videoH > 0 && srv.videoW > srv.videoH ? "h" : "v";
    }

    /** La ventana del celular está mostrando el video (para el aviso de manejo). */
    boolean mirageShowsPhone() { return act.mgLink != null && act.mgLink.getVisibility() == View.VISIBLE; }

    void mirageMetrics() {
        float W0 = act.auroraUi.premW(), H = act.boardH;
        boolean left = Mirage.windowLeft();
        act.mgShape = mirageShape();
        act.premHeadH = 0;
        act.premWide = false;
        act.premPillH = 0;
        act.dockTop = H;
        LinkServer srv = LinkServer.get();
        float a = srv != null && srv.videoW > 0 && srv.videoH > 0 ? srv.videoW / (float) srv.videoH : 9 / 19.5f;
        mgDockH = act.noDock ? 0 : act.vertical ? 84 : 78;
        if (act.vertical) {
            // pantalla vertical: la ventana a lo ancho arriba; debajo hora y clima, velocímetro y reproductor, y la barra
            mgWinX = MG_M; mgWinY = MG_M; mgWinW = W0 - 2 * MG_M;
            float maxH = H * 0.44f;
            mgWinH = "h".equals(act.mgShape) ? Math.min(maxH, (mgWinW - 2 * MG_PAD) / a + 2 * MG_PAD + MG_NAVGAP + MG_NAV) : maxH;
            mgColX = MG_M; mgColW = W0 - 2 * MG_M;
            mgTopH = act.shortVertical ? 136 : 156;
            mgMidY = mgWinY + mgWinH + MG_GAP + mgTopH + MG_GAP;
            mgMidH = H - MG_M - (mgDockH > 0 ? mgDockH + MG_GAP : 0) - mgMidY;
            mgBotY = 0; mgBotH = 0;
        } else if ("h".equals(act.mgShape)) {
            // celular en horizontal: la ventana ancha arriba (del lado elegido) y una fila abajo
            mgBotH = 116;
            mgColW = 312 + Math.min(80, act.ex * 0.3f);
            mgWinW = W0 - 2 * MG_M - MG_GAP - mgColW;
            mgWinH = H - 2 * MG_M - MG_GAP - mgBotH;
            mgWinX = left ? MG_M : W0 - MG_M - mgWinW;
            mgWinY = MG_M;
            mgColX = left ? mgWinX + mgWinW + MG_GAP : MG_M;
            mgTopH = 150;
            mgMidY = MG_M + mgTopH + MG_GAP;
            mgMidH = mgWinY + mgWinH - mgMidY;
            mgBotY = H - MG_M - mgBotH;
        } else {
            // sin celular o celular en vertical: la ventana alta (con la forma del celular) y las tarjetas al lado
            float vh = H - 2 * MG_M - 2 * MG_PAD - MG_NAV - MG_NAVGAP;
            mgWinW = "v".equals(act.mgShape) ? Math.max(250, Math.min(330, vh * a + 2 * MG_PAD)) : 282;
            mgWinH = H - 2 * MG_M;
            mgWinX = left ? MG_M : W0 - MG_M - mgWinW;
            mgWinY = MG_M;
            mgColX = left ? mgWinX + mgWinW + MG_GAP : MG_M;
            mgColW = W0 - 2 * MG_M - MG_GAP - mgWinW;
            mgTopH = 132;
            mgMidY = MG_M + mgTopH + MG_GAP;
            mgMidH = H - MG_M - (mgDockH > 0 ? mgDockH + MG_GAP : 0) - mgMidY;
            mgBotY = 0; mgBotH = 0;
        }
        // el mapa (y el video) van dentro de la ventana, arriba de la fila de estado
        act.mapX = mgWinX + MG_PAD; act.mapY = mgWinY + MG_PAD;
        act.mapW = mgWinW - 2 * MG_PAD; act.mapH = mgWinH - 2 * MG_PAD - MG_NAVGAP - MG_NAV;
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
    }

    /** Tarjeta de vidrio en el tablero (con su sombra). */
    Mirage.Card mgCard(Mirage.Shadows sh, float x, float y, float w, float hh, float r) {
        Mirage.Card c = new Mirage.Card(act, act.s, r, Main.LIGHT, act.premBgHolder);
        act.place(act.board, c, x, y, w, hh);
        if (sh != null) sh.add(x, y, w, hh, r);
        return c;
    }

    /** Texto sobre el vidrio: blanco con sombra en oscuro, oscuro en claro. */
    TextView mgTv(String t, float size, boolean muted, boolean medium) {
        TextView v = act.tv(t, size, muted ? Mirage.muted(Main.LIGHT) : Mirage.text(Main.LIGHT), medium);
        int sh = Mirage.textShadow(Main.LIGHT);
        if (sh != 0) v.setShadowLayer(3 * act.s, 0, 1 * act.s, sh);
        return v;
    }

    void buildMirage() {
        act.premHeadViews.clear();
        act.faroGauge = null; act.faroBar = null; act.faroWxIc = null; act.faroMaintBox = null; act.faroPillTv = null; act.faroPillIc = null;
        act.carbMaintBox = null; act.carbSetOpen = null;
        act.cdMaintBox = null; act.cdPlayerOuter = null; act.cdPlayerTab = null; act.cdMapShadow = null;
        act.cdPosTv = null; act.cdDurTv = null; act.cdVolTv = null; act.cdCityTv = null; act.cdTopWxTv = null; act.cdTopWxIc = null; act.cdTopWx = null;
        act.cdWxIc = null; act.cdWxDays = null;
        act.ckGauge = null; act.ckLogo = null; act.ckRing = null; act.ckHoleMask = null; act.ckTap = null; act.ckDot = null; act.ckMapUi = null;
        act.ckMaintBox = null; act.ckWxIc = null; act.ckWxTv = null; act.ckCityTv = null;
        act.topSpeedTv = null; act.topOilTv = null; act.topIconName = null; act.weatherBox = null;
        act.topNavPill = null; act.topNavIc = null; act.topNavDistTv = null;
        act.aaBtnTv = null; act.aaSubTv = null; act.cpSubTv = null;
        act.wifiIc = null; act.btIc = null; act.premTopRow = null;
        act.greetTv = act.tv("", 13, Main.MUTED, false);   // no se muestra (el reloj lo actualiza)
        // la velocidad va en el velocímetro; estos no se ven, pero showSpeed los actualiza
        act.speedTv = act.tv("0", 12, Main.TEXT, true);
        act.gpsDot = new View(act);
        act.gpsTv = act.tv("GPS", 11, Main.MUTED, false);
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 13, Main.MUTED, true);
        act.chipTv = null;
        act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null;
        float W0 = act.auroraUi.premW(), H = act.boardH;
        Mirage.Shadows sh = new Mirage.Shadows(act, act.s, Main.LIGHT);
        act.place(act.board, sh, 0, 0, W0, H);
        // ── la ventana del celular: el mapa en vivo sin celular; con celular, su pantalla encima ──
        act.mgWinCard = mgCard(sh, mgWinX, mgWinY, mgWinW, mgWinH, 30);
        act.tarjetas.buildAaCard();
        act.mgLink = new LinkView(act, act.s);
        act.mgLink.setOverlay(new Mirage.Corners(act, act.mgWinCard, 22 * act.s));   // esquinas redondas del video
        act.place(act.board, act.mgLink, act.mapX, act.mapY, act.mapW, act.mapH);
        act.mgMapCorners = new Mirage.Corners(act, act.mgWinCard, 22 * act.s);       // esquinas redondas del mapa
        act.place(act.board, act.mgMapCorners, act.mapX, act.mapY, act.mapW, act.mapH);
        act.mgNavRow = new LinearLayout(act);
        act.mgNavRow.setGravity(Gravity.CENTER_VERTICAL);
        act.place(act.board, act.mgNavRow, mgWinX + MG_PAD + 4, mgWinY + mgWinH - MG_PAD - MG_NAV, mgWinW - 2 * MG_PAD - 8, MG_NAV);
        renderMirageLink();
        // ── tarjetas ──
        boolean wx = act.prefs.getBoolean("weather_on", true);
        if (act.vertical) {
            float y = mgWinY + mgWinH + MG_GAP, cw = wx ? (mgColW - MG_GAP) * 0.56f : mgColW;
            buildMirageClock(sh, mgColX, y, cw, mgTopH, false);
            if (wx) buildMirageWeather(sh, mgColX + cw + MG_GAP, y, mgColW - cw - MG_GAP, mgTopH);
            float sw = act.showPlayer ? (mgColW - MG_GAP) * 0.44f : mgColW;
            buildMirageSpeed(sh, mgColX, mgMidY, sw, mgMidH);
            if (act.showPlayer) buildMiragePlayer(sh, mgColX + sw + MG_GAP, mgMidY, mgColW - sw - MG_GAP, mgMidH, false);
            else clearPlayerViews();
            if (mgDockH > 0) buildMirageDock(sh, mgColX, H - MG_M - mgDockH, mgColW, mgDockH);
        } else if ("h".equals(act.mgShape)) {
            buildMirageClock(sh, mgColX, MG_M, mgColW, mgTopH, true);
            buildMirageSpeed(sh, mgColX, mgMidY, mgColW, mgMidH);
            boolean grid = mgDockH > 0;
            float pw = grid ? mgWinW : W0 - 2 * MG_M;
            float px = grid ? mgWinX : MG_M;
            if (act.showPlayer) buildMiragePlayer(sh, px, mgBotY, pw, mgBotH, true);
            else clearPlayerViews();
            if (grid) buildMirageGrid(sh, mgColX, mgBotY, mgColW, mgBotH);
        } else {
            float cw = wx ? (mgColW - MG_GAP) * 1.35f / 2.35f : mgColW;
            buildMirageClock(sh, mgColX, MG_M, cw, mgTopH, false);
            if (wx) buildMirageWeather(sh, mgColX + cw + MG_GAP, MG_M, mgColW - cw - MG_GAP, mgTopH);
            float sw = act.showPlayer ? (mgColW - MG_GAP) / 2.25f : mgColW;
            buildMirageSpeed(sh, mgColX, mgMidY, sw, mgMidH);
            if (act.showPlayer) buildMiragePlayer(sh, mgColX + sw + MG_GAP, mgMidY, mgColW - sw - MG_GAP, mgMidH, false);
            else clearPlayerViews();
            if (mgDockH > 0) buildMirageDock(sh, mgColX, H - MG_M - mgDockH, mgColW, mgDockH);
        }
        // tocar sostenido un espacio libre del fondo abre la ventana del fondo
        act.board.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { mirageWallDialog(); return true; } });
        act.aceite.updateOilBadge();
        renderMirageWx();
    }

    void clearPlayerViews() { act.trackTv = null; act.artistTv = null; act.sourceTv = null; act.timePosTv = null; act.playerArt = null; act.playIc = null; }

    /** La fila de abajo de la ventana: el estado y, con el celular conectado, Atrás · Inicio · Recientes (· Girar) y Ampliar. */
    void renderMirageLink() {
        if (act.mgNavRow == null) return;
        if (act.mgLink != null) act.mgLink.refresh();
        // con el celular conectado el mapa se esconde (alrededor del video se ve el vidrio de la ventana)
        boolean video = act.mgLink != null && act.mgLink.getVisibility() != View.GONE;
        if (act.mapCardView != null) act.mapCardView.setVisibility(video ? View.INVISIBLE : View.VISIBLE);
        if (act.mgMapCorners != null) act.mgMapCorners.setVisibility(video ? View.INVISIBLE : View.VISIBLE);
        LinkServer srv = LinkServer.get();
        boolean conn = srv != null && srv.state == LinkServer.CONNECTED;
        String key = (conn ? "c" + srv.touchCapable + srv.rotateCapable : "i") + act.celular.phoneOn();
        if (key.equals(act.mgNavRow.getTag())) {
            if (conn) {
                float a = srv.canTouch() ? 1f : 0.45f;
                for (int i = 1; i < act.mgNavRow.getChildCount(); i++) {
                    View b = act.mgNavRow.getChildAt(i);
                    Object t = b.getTag();
                    if ("rot".equals(t)) b.setAlpha(srv.canRotate() ? 1f : 0.45f);
                    else if ("key".equals(t)) b.setAlpha(a);
                }
            }
            return;
        }
        act.mgNavRow.setTag(key);
        act.mgNavRow.removeAllViews();
        act.mgStatusTv = mgTv("", 13, !conn, true);
        // en la ventana angosta (celular en vertical) los botones ocupan la fila: solo el punto verde
        boolean narrowWin = mgWinW - 2 * MG_PAD < 400;
        act.mgStatusTv.setText(conn ? (narrowWin ? "●" : "● " + I18n.t("Conectado")) : "○ " + I18n.t("Sin celular"));
        if (conn) act.mgStatusTv.setTextColor(Main.LIGHT ? 0xFF1E8A4E : 0xFF7CF0AE);
        act.mgNavRow.addView(act.mgStatusTv, new LinearLayout.LayoutParams(0, -2, 1f));
        int ic = Mirage.text(Main.LIGHT), bg = Main.LIGHT ? 0x33FFFFFF : 0x29FFFFFF;
        float b = 34;
        if (conn) {
            int[] types = {PhonePanel.Glyph.BACK, PhonePanel.Glyph.HOME, PhonePanel.Glyph.RECENTS};
            final int[] keys = {Link.K_BACK, Link.K_HOME, Link.K_RECENTS};
            String[] names = {"Atrás", "Inicio", "Recientes"};
            for (int i = 0; srv.touchCapable && i < 3; i++) {
                final int k = keys[i];
                PhonePanel.Glyph g = new PhonePanel.Glyph(act, types[i], ic);
                g.setBackground(act.round(bg, b / 2));
                g.setContentDescription(I18n.t(names[i]));
                g.setTag("key");
                g.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { mirageKey(k); } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (b * act.s), (int) (b * act.s));
                lp.leftMargin = (int) (6 * act.s);
                act.mgNavRow.addView(g, lp);
            }
            if (srv.rotateCapable) {
                PhonePanel.Glyph g = new PhonePanel.Glyph(act, PhonePanel.Glyph.ROTATE, ic);
                g.setBackground(act.round(bg, b / 2));
                g.setContentDescription(I18n.t("Girar el celular"));
                g.setTag("rot");
                g.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { mirageRotate(); } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (b * act.s), (int) (b * act.s));
                lp.leftMargin = (int) (6 * act.s);
                act.mgNavRow.addView(g, lp);
            }
            if (!narrowWin) act.mgNavRow.addView(mirageSwapBtn(ic, bg, b), mirageSwapLp(b));   // en la ventana ancha cabe
            PhonePanel.Glyph ex = new PhonePanel.Glyph(act, PhonePanel.Glyph.EXPAND, ic);
            ex.setBackground(act.round(bg, b / 2));
            ex.setContentDescription(I18n.t("Ampliar"));
            ex.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { mirageExpand(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (b * act.s), (int) (b * act.s));
            lp.leftMargin = (int) (6 * act.s);
            act.mgNavRow.addView(ex, lp);
            renderMirageLink();   // atenúa los botones según el control táctil
        } else {
            // sin celular: un botón para conectarlo (abre el panel con los pasos y el código QR, o Ajustes si está apagado)
            LinearLayout go = new LinearLayout(act);
            go.setGravity(Gravity.CENTER_VERTICAL);
            go.setBackground(act.round(bg, b / 2));
            go.setPadding((int) (10 * act.s), 0, (int) (12 * act.s), 0);
            PhonePanel.Glyph g = new PhonePanel.Glyph(act, PhonePanel.Glyph.PHONE, ic);
            go.addView(g, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
            TextView t = mgTv("Conectar", 13, false, true);
            t.setPadding((int) (6 * act.s), 0, 0, 0);
            go.addView(t);
            go.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.celular.openPhonePanel(); } });
            act.mgNavRow.addView(go, new LinearLayout.LayoutParams(-2, (int) (b * act.s)));
            act.mgNavRow.addView(mirageSwapBtn(ic, bg, b), mirageSwapLp(b));
        }
    }

    /**
     * 2.46 r4: ⇄ pasa la ventana del celular al otro lado (lo mismo que Ajustes → Personalización → Ajustes de Mirage
     * Glass → Ventana del celular); sirve igual con el celular en vertical u horizontal. En pantallas verticales la
     * ventana va a lo ancho y no se muestra.
     */
    View mirageSwapBtn(int ic, int bg, float b) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(act.round(bg, b / 2));
        f.setContentDescription(I18n.t("Ventana del celular"));
        Mirage.Swap sw = new Mirage.Swap(act, ic);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s));
        lp.gravity = Gravity.CENTER;
        f.addView(sw, lp);
        if (act.vertical) f.setVisibility(View.GONE);
        f.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            act.prefs.edit().putString("mg_win", Mirage.windowLeft() ? "right" : "left").apply();
            act.rebuild();
        }});
        return f;
    }

    LinearLayout.LayoutParams mirageSwapLp(float b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (b * act.s), (int) (b * act.s));
        lp.leftMargin = (int) (6 * act.s);
        return lp;
    }

    void mirageKey(int key) {
        LinkServer srv = LinkServer.get();
        if (srv == null || srv.state != LinkServer.CONNECTED) return;
        if (!srv.canTouch()) { if (act.mgLink != null) act.mgLink.showHint(LinkView.touchHint(srv)); return; }
        srv.key(key);
    }

    void mirageRotate() {
        LinkServer srv = LinkServer.get();
        if (srv == null || srv.state != LinkServer.CONNECTED || act.mgLink == null) return;
        if (!srv.canRotate()) {
            act.mgLink.showHint(I18n.t("Para girar el celular desde aquí, permite «Mostrar sobre otras apps» en iGarage Connect"));
            return;
        }
        boolean land = !srv.landscape();
        srv.rotate(land);
        act.mgLink.showHint(I18n.t(land ? "Celular en horizontal: las apps que solo funcionan en vertical pueden verse raras" : "Celular como estaba"));
    }

    /** «Ampliar»: el panel del celular a toda la pantalla (la ventana le presta el video mientras está abierto). */
    void mirageExpand() {
        if (act.mgLink != null) act.mgLink.setActive(false);
        act.celular.openPhonePanel();
        if (act.ppanel != null && act.ppanel.isOpen()) act.ppanel.setExpanded(true);
        else if (act.mgLink != null) act.mgLink.setActive(true);
    }

    /** La hora en grande con la fecha (y el clima en una línea en la vista horizontal); Wi-Fi, Bluetooth y Ajustes arriba a la derecha. */
    void buildMirageClock(Mirage.Shadows sh, float x, float y, float w, float hh, boolean withWx) {
        Mirage.Card card = mgCard(sh, x, y, w, hh, MG_R);
        float p = 20;
        LinearLayout icons = new LinearLayout(act);
        icons.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        if (act.prefs.getBoolean("status_icons", true)) {
            act.wifiIc = act.statusIcon(icons, "wifi", new Runnable() { public void run() { act.toggleWifi(); } },
                new Runnable() { public void run() { act.openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { act.openSystemSettings(); } }); } });
            act.btIc = act.statusIcon(icons, "bluetooth", new Runnable() { public void run() { act.toggleBt(); } },
                new Runnable() { public void run() {
                    if (act.clwBt) act.inicioPred.openSlot(1);
                    else act.openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { act.inicioPred.openSlot(1); } });
                } });
            if (Main.LIGHT) { act.wifiIc.setColorFilter(Mirage.text(true)); act.btIc.setColorFilter(Mirage.text(true)); }
        }
        if (act.noDock) {
            FrameLayout apps = act.faroUi.faroIconBtn(Faro.I_APPS, 32, 18, 0);
            ((Faro.Icon) apps.getTag()).setColor(Mirage.text(Main.LIGHT));
            icons.addView(apps, new LinearLayout.LayoutParams((int) (34 * act.s), (int) (32 * act.s)));
            apps.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.cajon.openDrawer(); } });
        }
        FrameLayout gear = new FrameLayout(act);
        ImageView gi = act.icon("settings", 20);
        gi.setColorFilter(Mirage.text(Main.LIGHT));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s));
        glp.gravity = Gravity.CENTER;
        gear.addView(gi, glp);
        gear.setContentDescription(I18n.t("Ajustes"));
        icons.addView(gear, new LinearLayout.LayoutParams((int) (36 * act.s), (int) (32 * act.s)));
        gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openSettings(); } });
        float iw = (act.prefs.getBoolean("status_icons", true) ? 72 : 0) + (act.noDock ? 34 : 0) + 36;
        // la hora tan grande como quepa (sin el tamaño de letra de Apariencia: ya llena la tarjeta)
        float dateH = 18, wxH = withWx ? 22 : 0;
        float em = Math.min((w - 2 * p) / (act.vertical ? 3.4f : 3.9f), (hh - 2 * p + 6 - dateH - 8 - (wxH > 0 ? wxH + 8 : 0)) / 1.0f);
        em = Math.max(30, Math.min(withWx ? 54 : 64, em));
        act.timeTv = mgTv("", 1, false, false);
        act.timeTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, em * act.s);
        act.timeTv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        act.timeTv.setEllipsize(null);
        float block = em * 1.02f + 8 + dateH + (wxH > 0 ? wxH + 8 : 0), y0 = Math.max(12, (hh - block) / 2);
        act.place(card, act.timeTv, p - em * 0.04f, y0, w - 2 * p + em * 0.08f, em * 1.12f);
        act.dateTv = mgTv("", 15, true, false);
        act.place(card, act.dateTv, p, y0 + em * 1.02f + 8, w - 2 * p - iw, dateH);
        // Wi-Fi, Bluetooth y Ajustes a la derecha de la fecha (así nunca chocan con la hora grande)
        act.place(card, icons, w - 8 - iw, y0 + em * 1.02f + 8 + dateH / 2 - 16, iw, 32);
        act.mgClock = true;
        if (withWx) {
            LinearLayout r = new LinearLayout(act);
            r.setGravity(Gravity.CENTER_VERTICAL);
            act.mgWxIc = new Faro.Icon(act, Faro.I_CLOUD, Mirage.text(Main.LIGHT));
            act.mgWxIc.setStroke(1.8f);
            r.addView(act.mgWxIc, new LinearLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s)));
            act.mgWxTv = mgTv("--°", 15, false, true);
            act.mgWxTv.setPadding((int) (8 * act.s), 0, 0, 0);
            r.addView(act.mgWxTv, new LinearLayout.LayoutParams(0, -2, 1f));
            act.place(card, r, p, y0 + em * 1.02f + 8 + dateH + 8, w - 2 * p, wxH);
            if (!act.prefs.getBoolean("weather_on", true)) r.setVisibility(View.GONE);
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
        }
    }

    /** Clima: el ícono, la temperatura grande, el estado y la máxima/mínima. Tocarlo abre el detalle. */
    void buildMirageWeather(Mirage.Shadows sh, float x, float y, float w, float hh) {
        Mirage.Card card = mgCard(sh, x, y, w, hh, MG_R);
        float p = 18, is = Math.min(46, Math.min(hh * 0.4f, w * 0.26f));
        boolean stacked = act.vertical || w < 230;
        act.mgWxIc = new Faro.Icon(act, Faro.I_CLOUD, Mirage.text(Main.LIGHT));
        act.mgWxIc.setStroke(1.6f);
        float ts = Math.min(38, hh * 0.3f);
        float tx = stacked ? p : p + is + 14, tw = w - tx - p;
        float block = ts * 1.05f + 4 + 18 + 2 + 16;
        float y0 = Math.max(10, (hh - block) / 2);
        if (stacked) { act.place(card, act.mgWxIc, w - p - is, p - 4, is, is); }
        else act.place(card, act.mgWxIc, p, (hh - is) / 2, is, is);
        act.mgWxTv = mgTv("--°", ts, false, true);
        act.mgWxTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, ts * act.s);
        act.mgWxTv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        act.place(card, act.mgWxTv, tx, y0, tw, ts * 1.12f);
        act.mgWxDesc = mgTv("", 14, true, false);
        act.place(card, act.mgWxDesc, tx, y0 + ts * 1.05f + 4, tw, 18);
        act.mgWxHiLo = mgTv("", 13, true, false);
        act.place(card, act.mgWxHiLo, tx, y0 + ts * 1.05f + 4 + 18 + 2, tw, 16);
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
    }

    void renderMirageWx() {
        if (!(act.premium && Prem.mirage()) || act.mgWxTv == null) return;
        Weather.Now n = act.weatherNow;
        if (act.mgWxIc != null) act.mgWxIc.set(n != null ? Faro.weatherIcon(n.code, n.day) : Faro.I_CLOUD);
        if (act.mgWxDesc == null) {
            // la línea de la tarjeta de la hora (vista horizontal)
            act.mgWxTv.setText(n != null ? act.tarjetas.deg(n.temp) + " · " + I18n.t(Weather.describe(n.code)) : I18n.t(Double.isNaN(act.wLat) ? "Esperando la ubicación…" : "Cargando…"));
            return;
        }
        if (n == null) {
            act.mgWxTv.setText("--°");
            act.mgWxDesc.setText(I18n.t(Double.isNaN(act.wLat) ? "Esperando la ubicación…" : "Cargando…"));
            act.mgWxHiLo.setText("");
            return;
        }
        act.mgWxTv.setText(act.tarjetas.deg(n.temp));
        act.mgWxDesc.setText(I18n.t(Weather.describe(n.code)));
        String hl = "";
        if (!n.days.isEmpty()) {
            Weather.Day d = n.days.get(0);
            hl = I18n.t("Máx") + " " + act.tarjetas.deg(d.hi) + " · " + I18n.t("Mín") + " " + act.tarjetas.deg(d.lo);
        }
        act.mgWxHiLo.setText(hl);
    }

    /** Velocímetro (el estilo del ajuste «Velocímetro»; Mixto de fábrica) y el mantenimiento más cercano abajo. */
    void buildMirageSpeed(Mirage.Shadows sh, float x, float y, float w, float hh) {
        Mirage.Card card = mgCard(sh, x, y, w, hh, MG_R);
        float p = 18, headH = 18, mtH = 20;
        act.mgSpeedHead = mgTv("", 14, true, true);
        act.mgSpeedHead.setText(I18n.t("Velocidad") + " · GPS");
        act.place(card, act.mgSpeedHead, p + 2, 14, w - 2 * p, headH);
        act.mgGauge = new Mirage.Speed(act, act.s);
        act.mgGauge.setTheme(Main.LIGHT, Main.RED, Mirage.text(Main.LIGHT), Mirage.muted(Main.LIGHT));
        act.mgGauge.setUnit(act.tarjetas.useMph());
        int mode = act.prefs.contains("speedo") ? act.prefs.getInt("speedo", 2) : 2;
        if (mode < 0 || mode > 2) mode = 2;
        act.mgGauge.setMode(mode);
        if (!act.carSpeed) act.mgGauge.setAlpha(0.35f);
        float gy = 14 + headH + 2, gb = hh - 12 - mtH - 4;
        if (mode == 0) act.place(card, act.mgGauge, p, gy, w - 2 * p, gb - gy);
        else act.place(card, act.mgGauge, 8, gy, w - 16, gb - gy);
        LinearLayout mt = new LinearLayout(act);
        mt.setGravity(Gravity.CENTER_VERTICAL);
        act.mgMaintIc = act.icon("build", 17);
        act.mgMaintIc.setColorFilter(Mirage.text(Main.LIGHT));
        mt.addView(act.mgMaintIc, new LinearLayout.LayoutParams((int) (17 * act.s), (int) (17 * act.s)));
        act.mgMaintTv = mgTv("", 14, true, false);
        act.mgMaintTv.setPadding((int) (8 * act.s), 0, (int) (8 * act.s), 0);
        mt.addView(act.mgMaintTv, new LinearLayout.LayoutParams(0, -2, 1f));
        act.mgMaintLeftTv = mgTv("", 14, false, true);
        mt.addView(act.mgMaintLeftTv);
        act.place(card, mt, p + 2, hh - 12 - mtH, w - 2 * p - 2, mtH);
        mt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(act.C_MAINT); } });
        renderMirageMaint();
    }

    /** El mantenimiento más cercano (aceite o los de Ajustes → Mantenimientos) en una línea. */
    void renderMirageMaint() {
        if (act.mgMaintTv == null) return;
        final List<org.json.JSONObject> l = act.mant.maint();
        double best = Double.MAX_VALUE;
        int idx = -2;
        if (act.aceite.oilOn()) { best = (act.aceite.oilNextKm() - act.aceite.odoKm()) / Math.max(1, act.prefs.getFloat("oil_interval_km", 5000)); idx = -1; }
        for (int i = 0; i < l.size(); i++) {
            double f = act.mant.taskFrac(l.get(i));
            if (f < best) { best = f; idx = i; }
        }
        if (idx == -2) {
            act.mgMaintIc.setImageBitmap(act.asset("ic/build.png"));
            act.mgMaintTv.setText(I18n.t("Sin mantenimientos programados"));
            act.mgMaintLeftTv.setText("");
            return;
        }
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
        act.mgMaintIc.setImageBitmap(act.asset("ic/" + ic + ".png"));
        act.mgMaintTv.setText(name);
        act.mgMaintLeftTv.setText(left);
        act.mgMaintLeftTv.setTextColor(best <= 0 ? 0xFFFF6B5A : Mirage.text(Main.LIGHT));
    }

    /**
     * Reproductor: la carátula entera detrás y un vidrio que se funde con ella (abajo en la tarjeta alta, a la izquierda
     * en la fila de la vista horizontal); encima el título, el artista, la línea de tiempo y los botones.
     */
    void buildMiragePlayer(Mirage.Shadows sh, float x, float y, float w, float hh, boolean horiz) {
        FrameLayout card = new FrameLayout(act);
        act.place(act.board, card, x, y, w, hh);
        if (sh != null) sh.add(x, y, w, hh, MG_R);
        Mirage.Cover cov = new Mirage.Cover(act, act.s, act.asset("ic/music_note.png"), horiz, MG_R, Main.RED);
        card.addView(cov, new FrameLayout.LayoutParams(-1, -1));
        act.playerArt = cov;
        int white = 0xFFFFFFFF;
        float p = 20;
        act.trackTv = act.tv("Nada sonando", horiz ? 19 : 21, white, true);
        act.trackTv.setShadowLayer(3 * act.s, 0, 1 * act.s, 0x80000000);
        act.artistTv = act.tv("Radio, Bluetooth o USB", 14, 0xDBFFFFFF, false);
        act.artistTv.setShadowLayer(3 * act.s, 0, 1 * act.s, 0x80000000);
        act.sourceTv = act.tv("", 11, 0xB3FFFFFF, true);   // no se muestra aparte: va con el artista
        act.timePosTv = act.tv("", 12, 0xDBFFFFFF, false);
        act.faroBar = new Faro.Timeline(act, act.s, 0x4DFFFFFF, white);
        act.cdPosTv = act.tv("", 12, 0xDBFFFFFF, false);
        act.cdDurTv = act.tv("", 12, 0xDBFFFFFF, false);
        act.cdDurTv.setGravity(Gravity.RIGHT);
        FrameLayout prev = mgCtlBtn(Faro.I_PREV, 44, 26, false), next = mgCtlBtn(Faro.I_NEXT, 44, 26, false);
        FrameLayout play = new FrameLayout(act);
        GradientDrawable pb = act.round(0x38FFFFFF, 27);
        pb.setStroke(Math.max(1, (int) act.s), 0x59FFFFFF);
        play.setBackground(pb);
        act.playIc = new ImageView(act);
        act.playIc.setImageBitmap(act.asset("ic/play_arrow.png"));
        act.playIc.setColorFilter(white);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int) (28 * act.s), (int) (28 * act.s));
        plp.gravity = Gravity.CENTER;
        play.addView(act.playIc, plp);
        prev.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        next.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_NEXT));
        if (horiz) {
            float bw = Math.min(w * 0.62f, w - 40), cy = hh / 2, big = 50;
            float ctlW = 44 + 22 + big + 22 + 44, tx = p, tw = bw - ctlW - 18;
            act.place(card, act.trackTv, tx, cy - 32, tw, 24);
            act.place(card, act.artistTv, tx, cy - 6, tw, 18);
            act.place(card, act.faroBar, tx - 4, cy + 18, tw + 8, 14);
            float cx = tx + tw + 18;
            act.place(card, prev, cx, cy - 22, 44, 44);
            act.place(card, play, cx + 44 + 22, cy - big / 2, big, big);
            pb.setCornerRadius(big / 2 * act.s);
            act.place(card, next, cx + 44 + 22 + big + 22, cy - 22, 44, 44);
        } else {
            float big = 54, ctlY = hh - 16 - big;
            float lineY = ctlY - 10 - 16 - 14;
            act.place(card, act.cdPosTv, p, lineY + 16, 60, 16);
            act.place(card, act.cdDurTv, w - p - 60, lineY + 16, 60, 16);
            act.place(card, act.faroBar, p - 4, lineY, w - 2 * p + 8, 14);
            act.place(card, act.artistTv, p, lineY - 8 - 18, w - 2 * p, 18);
            act.place(card, act.trackTv, p, lineY - 8 - 18 - 2 - 26, w - 2 * p, 26);
            float cx = w / 2, sp = Math.min(26, (w - 2 * p - big - 88) / 2);
            act.place(card, prev, cx - big / 2 - sp - 44, ctlY + (big - 44) / 2, 44, 44);
            act.place(card, play, cx - big / 2, ctlY, big, big);
            act.place(card, next, cx + big / 2 + sp, ctlY + (big - 44) / 2, 44, 44);
        }
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.openMusicApp(); } });
        card.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.showPlayerDiag(); return true; } });
        act.exportarBt.renderTrack();
    }

    FrameLayout mgCtlBtn(int type, float box, float ic, boolean bg) {
        FrameLayout f = new FrameLayout(act);
        if (bg) f.setBackground(act.round(0x29FFFFFF, box / 2));
        Faro.Icon i = new Faro.Icon(act, type, 0xFFFFFFFF);
        i.setStroke(2f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (ic * act.s), (int) (ic * act.s));
        lp.gravity = Gravity.CENTER;
        f.addView(i, lp);
        return f;
    }

    /** Barra de apps de vidrio: los botones repartidos a lo ancho, con su nombre debajo si caben. */
    void buildMirageDock(Mirage.Shadows sh, float x, float y, float w, float hh) {
        Mirage.Card card = mgCard(sh, x, y, w, hh, hh / 2);
        final int n = act.dockCount;
        boolean label = act.dockLabels && hh >= 60 && w / n >= 58;
        float isz = Math.min((label ? 26 : 32) * act.cardsUi.cardsIconK(), hh - (label ? 30 : 16));
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < n; i++) row.addView(mirageDockItem(i, isz, label), new LinearLayout.LayoutParams(0, -1, 1f));
        act.place(card, row, 10, 0, w - 20, hh);
    }

    View mirageDockItem(final int i, float isz, boolean label) {
        String t = act.barra.dockTarget(i);
        boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
        Drawable appIc = t.startsWith("app:") ? act.barra.appIcon(t.substring(4)) : appStyle ? act.barra.fnAppIcon(t.substring(3)) : null;
        LinearLayout b = new LinearLayout(act);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        View ic;
        float sz = isz;
        int col = Mirage.text(Main.LIGHT);
        if (appIc != null) {
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(appIc);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ic = iv;
            sz = isz * 1.18f;
        } else {
            String id = t.startsWith("fn:") ? t.substring(3) : act.barra.dockDefault(i);
            if ("apps".equals(id)) { Faro.Icon fi = new Faro.Icon(act, Faro.I_APPS, col); fi.setStroke(2f); ic = fi; }
            else {
                ImageView iv = act.icon(act.barra.dockFn(id)[2], isz);
                iv.setColorFilter(col);
                ic = iv;
            }
        }
        b.addView(ic, new LinearLayout.LayoutParams((int) (sz * act.s), (int) (sz * act.s)));
        if (label) {
            TextView tl = mgTv(act.barra.dockName(i), 11.5f, false, false);
            tl.setGravity(Gravity.CENTER);
            tl.setPadding((int) (2 * act.s), (int) (5 * act.s), (int) (2 * act.s), 0);
            b.addView(tl, new LinearLayout.LayoutParams(-1, -2));
        }
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.runDock(i); } });
        b.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.carbonoUi.dockMenu(i, null); return true; } });
        return b;
    }

    /** Vista horizontal: las apps en una cuadrícula de 3×2 (con más de 6, la sexta abre el cajón). */
    void buildMirageGrid(Mirage.Shadows sh, float x, float y, float w, float hh) {
        Mirage.Card card = mgCard(sh, x, y, w, hh, MG_R);
        int n = Math.min(6, act.dockCount);
        float cw = (w - 16) / 3f, ch = (hh - 12) / 2f, t = Math.min(46, Math.min(cw, ch) - 8);
        int col = Mirage.text(Main.LIGHT);
        for (int k = 0; k < n; k++) {
            final int i = k;
            final boolean drawer = k == 5 && act.dockCount > 6;
            FrameLayout cell = new FrameLayout(act);
            FrameLayout tile = new FrameLayout(act);
            tile.setBackground(act.round(Main.LIGHT ? 0x4DFFFFFF : 0x29FFFFFF, 14));
            View ic;
            String tg = act.barra.dockTarget(i);
            boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
            Drawable appIc = drawer ? null : tg.startsWith("app:") ? act.barra.appIcon(tg.substring(4)) : appStyle ? act.barra.fnAppIcon(tg.substring(3)) : null;
            float is;
            if (appIc != null) {
                ImageView iv = new ImageView(act);
                iv.setImageDrawable(appIc);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                ic = iv;
                is = t * 0.78f;
                tile.setBackground(null);
            } else {
                String id = drawer ? "apps" : tg.startsWith("fn:") ? tg.substring(3) : act.barra.dockDefault(i);
                if ("apps".equals(id)) { Faro.Icon fi = new Faro.Icon(act, Faro.I_APPS, col); fi.setStroke(2f); ic = fi; }
                else { ImageView iv = act.icon(act.barra.dockFn(id)[2], t * 0.5f); iv.setColorFilter(col); ic = iv; }
                is = t * 0.5f;
            }
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams((int) (is * act.s), (int) (is * act.s));
            ilp.gravity = Gravity.CENTER;
            tile.addView(ic, ilp);
            FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams((int) (t * act.s), (int) (t * act.s));
            tlp.gravity = Gravity.CENTER;
            cell.addView(tile, tlp);
            cell.setContentDescription(drawer ? I18n.t("Apps") : act.barra.dockName(i));
            act.place(card, cell, 8 + cw * (k % 3), 6 + ch * (k / 3), cw, ch);
            cell.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (drawer) act.cajon.openDrawer(); else act.carbonoUi.runDock(i); } });
            if (!drawer) cell.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.carbonoUi.dockMenu(i, null); return true; } });
        }
    }

    // ── ventana «Fondo de Mirage Glass» ──

    /** Elegir el fondo (9 incluidos o una imagen propia), el vidrio, cuánto se oscurece el fondo y el modo. */
    void mirageWallDialog() {
        if (!(act.premium && Prem.mirage())) return;
        final float keep = act.s;
        act.s = act.uiS;
        try { mirageWallDialogIn(); } finally { act.s = keep; }
    }

    /** La ventana del fondo abierta (se pinta sobre todo, con el vidrio del tema). */
    FrameLayout mgWallOv;

    boolean mirageWallOpen() { return mgWallOv != null && mgWallOv.getParent() != null; }

    void closeMirageWall() {
        if (mgWallOv != null && mgWallOv.getParent() != null) ((ViewGroup) mgWallOv.getParent()).removeView(mgWallOv);
        mgWallOv = null;
    }

    /**
     * 2.46 r4: la ventana del fondo con el mismo vidrio de las tarjetas (antes era la ventana común de iGARAGE): el
     * título y el texto alineados con su margen, los fondos en una cuadrícula, una línea, las tres filas de píldoras al
     * lado de su nombre y Cancelar · Aplicar abajo a la derecha, como el diseño aprobado.
     */
    void mirageWallDialogIn() {
        closeMirageWall();
        final String[] sel = {Mirage.wall()};
        final int[] glass = {Mirage.glassLevel()}, dim = {Mirage.dimLevel()};
        String tm = act.prefs.getString("theme", "dark");
        final int[] mode = {"light".equals(tm) ? 1 : "auto".equals(tm) ? 2 : "dark".equals(tm) ? 0 : -1};
        final FrameLayout ov = new FrameLayout(act);
        ov.setBackgroundColor(Main.LIGHT ? 0x40000000 : 0x8C000000);
        ov.setClickable(true);
        ov.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeMirageWall(); } });
        float W = act.root.getWidth() / act.s, H = act.root.getHeight() / act.s;
        if (W <= 0 || H <= 0) { W = act.auroraUi.premW(); H = act.boardH; }
        float cw = Math.min(W - 40, 820), pad = 28, gap = 14;
        final List<String> ids = new ArrayList<String>(java.util.Arrays.asList(Mirage.WALLS));
        if (Mirage.ownFile().exists()) ids.add(Mirage.OWN);
        int total = ids.size() + 1, per = cw >= 640 ? 5 : cw >= 480 ? 4 : 3, rows = (total + per - 1) / per;
        float tw = (cw - 2 * pad - (per - 1) * gap) / per, th = tw * 0.6f;
        float contentH = 26 + 6 + 18 + 16 + rows * (th + 26 + 10) + 22 + 3 * 46 + 18 + 46;
        float ch = Math.min(H - 32, contentH + 2 * 24);
        final Mirage.Card card = new Mirage.Card(act, act.s, 28, Main.LIGHT, act.premBgHolder);
        card.setClickable(true);   // un toque dentro no la cierra
        act.place(ov, card, (W - cw) / 2, (H - ch) / 2, cw, ch);
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        card.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (pad * act.s), (int) (24 * act.s), (int) (pad * act.s), (int) (24 * act.s));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        TextView title = mgTv("Fondo de Mirage Glass", 22, false, true);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView sub = mgTv("Se ve detrás del vidrio. Elige uno incluido o una imagen tuya.", 13.5f, true, false);
        Personalizacion.multiLine(sub);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = (int) (4 * act.s);
        col.addView(sub, slp);
        final List<Mirage.Tile> tiles = new ArrayList<Mirage.Tile>();
        LinearLayout row = null;
        for (int k = 0; k < total; k++) {
            if (k % per == 0) {
                row = new LinearLayout(act);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.topMargin = (int) ((k == 0 ? 16 : 10) * act.s);
                col.addView(row, rl);
            }
            LinearLayout cell = new LinearLayout(act);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            String name;
            if (k < ids.size()) {
                final String id = ids.get(k);
                final Mirage.Tile t = new Mirage.Tile(act, act.s, id);
                t.selected = id.equals(sel[0]);
                tiles.add(t);
                cell.addView(t, new LinearLayout.LayoutParams((int) (tw * act.s), (int) (th * act.s)));
                name = Mirage.wallName(id);
                cell.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    sel[0] = id;
                    for (Mirage.Tile o : tiles) { o.selected = o == t; o.invalidate(); }
                }});
            } else {
                // «Elegir imagen…»: de la memoria o una USB (con miniaturas) o de la galería
                LinearLayout add = new LinearLayout(act);
                add.setOrientation(LinearLayout.VERTICAL);
                add.setGravity(Gravity.CENTER);
                GradientDrawable ad = new GradientDrawable();
                ad.setCornerRadius(12 * act.s);
                ad.setColor(Main.LIGHT ? 0x1AFFFFFF : 0x0FFFFFFF);
                ad.setStroke(Math.max(1, (int) (1.5f * act.s)), Main.LIGHT ? 0x80000000 : 0x8CFFFFFF, 6 * act.s, 4 * act.s);
                add.setBackground(ad);
                ImageView fi = act.icon("folder", 22);
                fi.setColorFilter(Mirage.text(Main.LIGHT));
                add.addView(fi, new LinearLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s)));
                TextView at = mgTv("Memoria o USB", 11, false, true);
                at.setGravity(Gravity.CENTER);
                at.setPadding(0, (int) (5 * act.s), 0, 0);
                add.addView(at, new LinearLayout.LayoutParams(-1, -2));
                cell.addView(add, new LinearLayout.LayoutParams((int) (tw * act.s), (int) (th * act.s)));
                name = "Elegir imagen…";
                cell.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    closeMirageWall();
                    mirageOwnImage();
                }});
            }
            TextView nm = mgTv(name, 12, false, false);
            nm.setGravity(Gravity.CENTER);
            nm.setPadding(0, (int) (6 * act.s), 0, 0);
            cell.addView(nm, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (k % per > 0) clp.leftMargin = (int) (gap * act.s);
            row.addView(cell, clp);
        }
        for (int k = total % per; k > 0 && k < per; k++) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            clp.leftMargin = (int) (gap * act.s);
            row.addView(new View(act), clp);
        }
        View line = new View(act);
        line.setBackgroundColor(Main.LIGHT ? 0x26000000 : 0x24FFFFFF);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, Math.max(1, (int) act.s));
        llp.topMargin = llp.bottomMargin = (int) (12 * act.s);
        col.addView(line, llp);
        col.addView(mgSeg("Vidrio", new String[]{"Suave", "Medio", "Fuerte"}, glass), segLp());
        col.addView(mgSeg("Oscurecer el fondo", new String[]{"No", "Un poco", "Más"}, dim), segLp());
        col.addView(mgSeg("Modo", new String[]{"Oscuro", "Claro", "Automático"}, mode), segLp());
        LinearLayout btns = new LinearLayout(act);
        btns.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        TextView cancel = mgTv("Cancelar", 15, false, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding((int) (26 * act.s), 0, (int) (26 * act.s), 0);
        cancel.setBackground(act.round(Main.LIGHT ? 0x1F000000 : 0x29FFFFFF, 22));
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeMirageWall(); } });
        btns.addView(cancel, new LinearLayout.LayoutParams(-2, (int) (44 * act.s)));
        TextView ok = act.tv("Aplicar", 15, 0xFFFFFFFF, true);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding((int) (30 * act.s), 0, (int) (30 * act.s), 0);
        ok.setBackground(act.round(Main.RED, 22));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, (int) (44 * act.s));
        olp.leftMargin = (int) (12 * act.s);
        btns.addView(ok, olp);
        ok.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            closeMirageWall();
            SharedPreferences.Editor e = act.prefs.edit().putString("mg_wall", sel[0]).putInt("mg_glass", glass[0]).putInt("mg_dim", dim[0]);
            if (mode[0] >= 0) e.putString("theme", mode[0] == 1 ? "light" : mode[0] == 2 ? "auto" : "dark");
            e.apply();
            act.applyThemeNow(); act.applyAccent(); act.rebuild();
            if (act.settingsView != null) act.showSettings(act.settingsCat);
        }});
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = (int) (18 * act.s);
        col.addView(btns, blp);
        act.root.addView(ov, new FrameLayout.LayoutParams(-1, -1));
        mgWallOv = ov;
    }

    LinearLayout.LayoutParams segLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (10 * act.s);
        return lp;
    }

    /** Fila con el nombre y, al lado, botones tipo píldora (el elegido con el color de acento). */
    View mgSeg(String label, String[] opts, final int[] val) {
        LinearLayout r = new LinearLayout(act);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = mgTv(label, 15, false, false);
        r.addView(l, new LinearLayout.LayoutParams((int) (180 * act.s), -2));
        final List<TextView> bs = new ArrayList<TextView>();
        final List<GradientDrawable[]> bgs = new ArrayList<GradientDrawable[]>();
        for (int i = 0; i < opts.length; i++) {
            final int k = i;
            final TextView b = act.tv(opts[i], 14, Mirage.text(Main.LIGHT), true);
            b.setGravity(Gravity.CENTER);
            b.setEllipsize(null);
            b.setPadding(0, 0, 0, 0);
            bs.add(b);
            bgs.add(new GradientDrawable[]{act.round(Main.LIGHT ? 0x1F000000 : 0x29FFFFFF, 18), act.round(Main.RED, 18)});
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                val[0] = k;
                for (int j = 0; j < bs.size(); j++) mgSegStyle(bs.get(j), bgs.get(j), j == k);
            }});
            mgSegStyle(b, bgs.get(i), i == val[0]);
            // ancho medido a mano: con el alto fijo y la letra media, Android 14 recortaba la última letra («Suav»)
            int bw = (int) Math.ceil(b.getPaint().measureText(b.getText().toString()) + 34 * act.s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(bw, (int) (36 * act.s));
            if (i > 0) lp.leftMargin = (int) (8 * act.s);
            r.addView(b, lp);
        }
        return r;
    }

    void mgSegStyle(TextView b, GradientDrawable[] bg, boolean on) {
        b.setBackground(on ? bg[1] : bg[0]);
        b.setTextColor(on ? 0xFFFFFFFF : Mirage.text(Main.LIGHT));
    }

    /** «Elegir imagen…»: de la memoria o una USB (con miniaturas) o de la galería; se guarda una copia para el fondo. */
    void mirageOwnImage() {
        new TB(act, Main.dlg())
            .setTitle("Elegir imagen…")
            .setItems(new String[]{"Memoria / USB", "Galería"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                final Main.ImageCb read = new Main.ImageCb() { public void on(CarPhoto.Opener o) { mirageSaveOwn(o); } };
                if (w == 0 && Canal.PLAY && Store.saf()) act.pickImageDocument(Main.REQ_ICON, read);
                else if (w == 0) {
                    act.findImages(20000, "Buscando imágenes…", new Main.FilesCb() { public void on(List<File> found) {
                        if (found.isEmpty()) { act.toast("No encontré imágenes (.png/.jpg). Cópialas a la memoria USB o a Download."); return; }
                        float keep = act.s;
                        act.s = act.uiS;
                        try { act.cajon.imageList(found, read); } finally { act.s = keep; }
                    }});
                } else {
                    try {
                        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.setType("image/*");
                        act.iconWait = read;
                        act.startActivityForResult(Intent.createChooser(i, I18n.t("Elige la imagen")), Main.REQ_ICON);
                    } catch (Throwable e) { act.iconWait = null; act.toast("No se pudo abrir la imagen"); }
                }
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Guarda la imagen elegida (achicada a lo justo, en JPEG) y la pone de fondo. */
    void mirageSaveOwn(final CarPhoto.Opener o) {
        final Main.ProgressDialogLite pd = act.new ProgressDialogLite("Abriendo la imagen…");
        new Thread(new Runnable() { public void run() {
            boolean ok = false;
            try {
                Bitmap src = CarPhoto.decode(o);
                if (src != null) {
                    float k = Math.min(1f, 1600f / Math.max(src.getWidth(), src.getHeight()));
                    Bitmap b = k < 1f ? Bitmap.createScaledBitmap(src, Math.round(src.getWidth() * k), Math.round(src.getHeight() * k), true) : src;
                    java.io.FileOutputStream out = new java.io.FileOutputStream(Mirage.ownFile());
                    ok = b.compress(Bitmap.CompressFormat.JPEG, 88, out);
                    out.close();
                    if (b != src) b.recycle();
                    src.recycle();
                }
            } catch (Throwable e) { Guard.log("Mirage: imagen propia: " + e); }
            final boolean fok = ok;
            act.runOnUiThread(new Runnable() { public void run() {
                pd.dismiss();
                if (!fok) { act.toast("No se pudo abrir la imagen"); return; }
                act.prefs.edit().putString("mg_wall", Mirage.OWN).apply();
                act.rebuild();
                mirageWallDialog();
            }});
        }}).start();
    }
}
