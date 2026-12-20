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
final class FaroUi {
    final Main act;

    FaroUi(Main act) { this.act = act; }


    // (vive en CobaltoUi.java)

    // ───────────────────────── tema premium «Faro» (2.25, Bloque 16) ─────────────────────────
    // Horizontal: columna izquierda con el velocímetro arriba y el carro visto desde arriba (sin tarjeta, sobre el
    // fondo); la barra de estado arriba a la derecha; el mapa en trazo en el centro; clima y mantenimientos a la
    // derecha; el reproductor horizontal debajo del mapa y los mantenimientos; la barra de apps compacta abajo.
    // Vertical: el mapa arriba; debajo, la columna (velocímetro + carro) junto al clima y los mantenimientos; el
    // reproductor y la barra. Sin «Solo mapa» (tema fijo, como Cobalto).

    private float faroColX, faroColY, faroColW, faroColH, faroRX, faroRW, faroWxY, faroWxH, faroMtY, faroMtH,
        faroPlX, faroPlY, faroPlW, faroPlH, faroTopX;
    /** Modo del último inicio armado con Faro (null = ninguno todavía): para encender o apagar los faros. */
    static Boolean faroLastLight;

    void faroMetrics() {
        float W0 = act.auroraUi.premW();
        act.premHeadH = 0;
        act.premWide = false;
        act.premPillH = act.noDock ? 0 : act.vertical ? 60 : 56;
        act.dockTop = act.noDock ? act.boardH : act.boardH - 10 - act.premPillH;
        float bottom = act.dockTop - (act.noDock ? 12 : 10), top = 8, topH = 34;
        faroPlH = act.showPlayer ? (act.vertical ? 80 : 74) : 0;
        faroPlY = bottom - faroPlH;
        float above = faroPlY - (act.showPlayer ? 10 : 0);   // donde terminan el mapa y las tarjetas
        boolean wx = act.prefs.getBoolean("weather_on", true);
        if (act.vertical) {
            float rh = act.shortVertical ? 300 : Math.max(300, Math.min(470, act.boardH * 0.36f));
            float ry = above - rh;
            faroTopX = 12;
            act.mapX = 12; act.mapY = top + topH + 4; act.mapW = W0 - 24;
            act.mapH = Math.max(120, ry - 10 - act.mapY);
            faroColX = 12; faroColY = ry; faroColW = 290; faroColH = rh;
            faroRX = faroColX + faroColW + 12; faroRW = W0 - 12 - faroRX;
            faroWxY = ry; faroWxH = wx ? Math.round(rh * 0.54f) : 0;
            faroPlX = 12; faroPlW = W0 - 24;
        } else {
            // la columna llega hasta el borde de abajo: la barra de apps va solo debajo del reproductor
            faroColX = 12; faroColY = top; faroColW = 292 + Math.min(64, act.ex / 6f); faroColH = act.boardH - top;
            float rx0 = faroColX + faroColW + 12;
            faroRW = 324 + Math.min(48, act.ex / 8f);
            faroRX = W0 - 12 - faroRW;
            faroTopX = rx0;
            act.mapX = rx0; act.mapY = top + topH + 4; act.mapW = faroRX - 12 - rx0;
            act.mapH = Math.max(120, above - act.mapY);
            faroWxY = act.mapY; faroWxH = wx ? Math.round(act.mapH * 0.54f) : 0;
            faroPlX = rx0; faroPlW = W0 - 12 - rx0;
        }
        faroMtY = wx ? faroWxY + faroWxH + 10 : faroWxY;
        faroMtH = (act.vertical ? faroColY + faroColH : act.mapY + act.mapH) - faroMtY;
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
    }

    void buildFaro() {
        act.premHeadViews.clear();
        act.faroGauge = null; act.faroBar = null; act.faroWxIc = null; act.faroMaintBox = null; act.faroPillTv = null; act.faroPillIc = null;
        buildFaroTop();
        // en claro, el área del mapa con la misma sombra que las tarjetas (el mapa la tapa por dentro)
        if (Main.LIGHT) {
            View sh = new View(act);
            sh.setBackground(new Faro.Card(true, 20 * act.s, 8 * act.s, act.s));
            act.place(act.board, sh, act.mapX - 8, act.mapY - 8, act.mapW + 16, act.mapH + 16);
        }
        act.tarjetas.buildAaCard();
        buildFaroColumn();
        if (faroWxH > 0) buildFaroWeather(faroRX, faroWxY, faroRW, faroWxH);
        else { act.faroWxIc = null; act.panelWx = null; }
        buildFaroMaint(faroRX, faroMtY, faroRW, faroMtH);
        if (act.showPlayer) buildFaroPlayer(faroPlX, faroPlY, faroPlW, faroPlH);
        else { act.trackTv = null; act.artistTv = null; act.sourceTv = null; act.timePosTv = null; act.playerArt = null; act.playIc = null; }
        if (!act.noDock) buildFaroDock();
        act.aceite.updateOilBadge();
    }

    /** Tarjeta translúcida de Faro. Devuelve el marco interior (w×hh) donde van las vistas. */
    FrameLayout faroCard(float x, float y, float w, float hh) {
        float m = 8;
        FrameLayout outer = new FrameLayout(act);
        outer.setBackground(new Faro.Card(Main.LIGHT, 18 * act.s, m * act.s, act.s));
        act.place(act.board, outer, x - m, y - m, w + 2 * m, hh + 2 * m);
        FrameLayout inner = new Faro.Clip(act);
        act.place(outer, inner, m, m, w, hh);
        if (Faro.nextShape != 0 || Faro.nextR >= 0) Faro.clipTo(inner, Faro.nextShape, (Faro.nextR >= 0 ? Faro.nextR : 18) * act.s);
        return Faro.fitBody(inner, Faro.nextShape, Faro.nextPath, w, hh, act.s);
    }

    /** Botón con un ícono de trazo centrado (área de toque más grande que el ícono). */
    FrameLayout faroIconBtn(int type, float box, float ic, int bg) {
        FrameLayout f = new FrameLayout(act);
        if (bg != 0) {
            GradientDrawable d = act.round(bg, box * 0.3f);
            if (Main.LIGHT) d.setStroke(Math.max(1, (int) act.s), 0x14000000);
            f.setBackground(d);
        }
        Faro.Icon i = new Faro.Icon(act, type, Main.TEXT);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (ic * act.s), (int) (ic * act.s));
        lp.gravity = Gravity.CENTER;
        f.addView(i, lp);
        f.setTag(i);
        return f;
    }

    /** Barra de estado: hora y fecha a la izquierda; Wi-Fi, Bluetooth (y Apps sin barra) y Ajustes a la derecha. */
    void buildFaroTop() {
        float W0 = act.auroraUi.premW(), x = faroTopX, w = W0 - 12 - x;
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        act.greetTv = act.tv("", 13, Main.MUTED, false);   // no se muestra (el reloj lo actualiza)
        act.timeTv = act.tv("", 17, Main.TEXT, true);
        act.dateTv = act.tv("", 13, Main.MUTED, false);
        act.dateTv.setPadding((int) (10 * act.s), 0, 0, 0);
        row.addView(act.timeTv);
        row.addView(act.dateTv);
        act.place(act.board, row, x + 4, 8, w * 0.6f, 34);
        act.premTopRow = row;
        act.topSpeedTv = null; act.topOilTv = null; act.topIconName = null; act.weatherBox = null;
        act.topNavPill = null; act.topNavIc = null; act.topNavDistTv = null;

        LinearLayout right = new LinearLayout(act);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.wifiIc = null;
        act.btIc = null;
        act.addCarData(right);
        if (act.prefs.getBoolean("status_icons", true)) {
            LinearLayout st = new LinearLayout(act);
            st.setGravity(Gravity.CENTER_VERTICAL);
            act.wifiIc = act.statusIcon(st, "wifi", new Runnable() { public void run() { act.toggleWifi(); } },
                new Runnable() { public void run() { act.openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { act.openSystemSettings(); } }); } });
            act.btIc = act.statusIcon(st, "bluetooth", new Runnable() { public void run() { act.toggleBt(); } },
                new Runnable() { public void run() {
                    if (act.clwBt) act.inicioPred.openSlot(1);
                    else act.openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { act.inicioPred.openSlot(1); } });
                } });
            right.addView(st);
        }
        if (act.noDock) {
            FrameLayout apps = faroIconBtn(Faro.I_APPS, 32, 16, Faro.tile(Main.LIGHT));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams((int) (32 * act.s), (int) (32 * act.s));
            alp.leftMargin = (int) (8 * act.s);
            right.addView(apps, alp);
            apps.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.cajon.openDrawer(); } });
        }
        FrameLayout gear = act.circleIcon("settings", 32, 18, 0);
        GradientDrawable gd = act.round(Faro.tile(Main.LIGHT), 16);
        if (Main.LIGHT) gd.setStroke(Math.max(1, (int) act.s), 0x14000000);
        gear.setBackground(gd);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams((int) (32 * act.s), (int) (32 * act.s));
        glp.leftMargin = (int) (8 * act.s);
        right.addView(gear, glp);
        gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openSettings(); } });
        act.place(act.board, right, x + w * 0.4f, 9, w * 0.6f, 32);
    }

    /** Columna izquierda: velocímetro arriba, nombre del vehículo con el GPS y el carro visto desde arriba. */
    void buildFaroColumn() {
        float x = faroColX, y = faroColY, w = faroColW, hh = faroColH;
        float D = act.carSpeed ? Math.min(w - 36, act.vertical ? hh * 0.36f : (act.boardH - 16) * 0.33f) : 0;
        float gx = x + (w - D) / 2, gy = y + 6;
        float labelH = 20, carMax = Math.min(hh * 0.70f, 380);
        float labelY = act.carSpeed ? gy + D + 2 : y + Math.max(4, (hh - carMax - labelH - 4) * 0.40f);
        // el carro (y su sombra) llega hasta abajo: en horizontal, hasta el borde de la pantalla
        float carY = labelY + labelH + 2, carH = Math.max(60, act.carSpeed ? y + hh - carY : Math.min(carMax, y + hh - carY));
        String col = Faro.car(act.prefs.getString("faro_car", "silver"));
        Faro.Car car = new Faro.Car(act, col, Main.LIGHT);
        act.place(act.board, car, x, carY, w, carH);
        car.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(Main.C_VEHICLE); } });
        car.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { chooseFaroCar(); return true; } });
        // faros: encendidos en oscuro; al pasar de claro a oscuro se encienden y de oscuro a claro se apagan
        android.graphics.RectF cr = Faro.carRect(w * act.s, carH * act.s);
        float lampY = carY + (cr.top + cr.height() * Faro.LAMP_Y) / act.s;
        float lxL = (cr.left + cr.width() * Faro.LAMP_X) / act.s, lxR = (cr.left + cr.width() * (1 - Faro.LAMP_X)) / act.s;
        float bTop = act.carSpeed ? y : Math.max(y, lampY - 160), bH = lampY + 16 - bTop;
        Boolean prev = faroLastLight;
        faroLastLight = Main.LIGHT;
        boolean fadeOut = Main.LIGHT && prev != null && !prev;
        if ((!Main.LIGHT || fadeOut) && bH > 40) {
            float poolY = act.carSpeed ? gy + D * 0.80f - bTop : (lampY - bTop) * 0.25f;
            final Faro.Beams beams = new Faro.Beams(act, act.s, new float[]{lxL * act.s, (lampY - bTop) * act.s, lxR * act.s, (lampY - bTop) * act.s},
                (act.carSpeed ? gy + D * 0.5f - bTop : 0) * act.s, w / 2 * act.s, poolY * act.s, w * 0.42f * act.s);
            act.place(act.board, beams, x, bTop, w, bH);
            if (fadeOut) {
                beams.setAlpha(1f);
                act.auroraUi.afterFirstFrame(new Runnable() { public void run() {
                    beams.animate().alpha(0f).setStartDelay(AuroraUi.dur(150)).setDuration(AuroraUi.dur(700)).withLayer().withEndAction(new Runnable() { public void run() {
                        if (beams.getParent() instanceof ViewGroup) ((ViewGroup) beams.getParent()).removeView(beams);
                    }});
                }});
            } else if (prev == null || prev) {
                beams.setAlpha(0f);
                act.auroraUi.afterFirstFrame(new Runnable() { public void run() {
                    beams.animate().alpha(1f).setStartDelay(AuroraUi.dur(150)).setDuration(AuroraUi.dur(900))
                        .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator()).withLayer();
                }});
            }
        }
        // velocímetro (mixto por defecto en Faro si nunca se eligió uno)
        act.speedTv = act.tv("0", 12, Main.TEXT, true);   // no se muestra: el número va en el velocímetro
        act.carGauge = null; act.mapGauge = null;
        if (act.carSpeed) {
            act.faroGauge = new FaroGauge(act, act.s);
            act.faroGauge.setTheme(Main.LIGHT, Main.TEXT, Main.MUTED);
            act.faroGauge.setUnit(act.tarjetas.useMph());
            act.faroGauge.setMode(act.prefs.contains("speedo") ? act.prefs.getInt("speedo", 2) : 2);
            act.place(act.board, act.faroGauge, gx, gy, D, D);
        }
        // nombre del vehículo y el GPS (donde la referencia dice «Comfort»)
        LinearLayout lab = new LinearLayout(act);
        lab.setGravity(Gravity.CENTER);
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 13, Main.MUTED, true);
        act.carTv.setMaxWidth((int) ((w - 90) * act.s));
        lab.addView(act.carTv);
        act.gpsDot = new View(act);
        act.gpsDot.setBackground(act.round(Main.MUTED, 4));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams((int) (7 * act.s), (int) (7 * act.s));
        dlp.leftMargin = (int) (10 * act.s);
        lab.addView(act.gpsDot, dlp);
        act.gpsTv = act.tv("GPS", 11, Main.MUTED, false);
        act.gpsTv.setPadding((int) (5 * act.s), 0, 0, 0);
        lab.addView(act.gpsTv);
        act.place(act.board, lab, x, labelY, w, labelH);
        act.chipTv = null;
        act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null;
    }

    /**
     * Pantalla sencilla (la típica de los radios: 1024×600, 1280×720…): lado corto ≤ 720 px y densidad ≤ 240. En
     * esas pantallas el mapa de Faro va más fuerte por defecto; en celulares y tabletas de alta resolución, suave.
     */
    boolean simpleScreen() {
        android.util.DisplayMetrics dm = act.getResources().getDisplayMetrics();
        return Math.min(dm.widthPixels, dm.heightPixels) <= 720 && dm.densityDpi <= 240;
    }

    /** Elegir el color del carro (presión larga sobre el carro o Ajustes → Personalización). */
    void chooseFaroCar() {
        final String[] cols = Faro.CAR_COLORS;
        String[] names = new String[cols.length];
        for (int i = 0; i < cols.length; i++) names[i] = I18n.t(Faro.CAR_NAMES[i]);
        int sel = Math.max(0, java.util.Arrays.asList(cols).indexOf(Faro.car(act.prefs.getString("faro_car", "silver"))));
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Color del carro"))
            .setSingleChoiceItems(names, sel, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int which) {
                d.dismiss();
                act.prefs.edit().putString("faro_car", cols[which]).apply();
                act.rebuild();
                if (act.settingsView != null) act.showSettings(act.settingsCat);
            }})
            .show();
    }

    /** Clima: ciudad, temperatura grande, máxima/mínima, estado, lluvia y humedad, y las próximas horas abajo. */
    void buildFaroWeather(float x, float y, float w, float hh) {
        act.faroHrIc = 22; act.faroHrGap = 8;
        FrameLayout card = faroCard(x, y, w, hh);
        float m = 16;
        act.faroCityTv = act.tv("Clima", 13, Main.MUTED, true);
        act.place(card, act.faroCityTv, m, 14, w * 0.56f - m, 18);
        act.faroTempTv = act.tv("--°", 46, Main.TEXT, false);
        act.faroTempTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        act.place(card, act.faroTempTv, m - 2, 34, w * 0.52f, 54);
        act.faroHiLoTv = act.tv("", 12, Main.MUTED, false);
        act.place(card, act.faroHiLoTv, m, 92, w * 0.5f, 16);
        float is = 40;
        act.faroWxIc = new Faro.Icon(act, Faro.I_CLOUD, Main.TEXT);
        act.faroWxIc.setStroke(1.35f);
        act.place(card, act.faroWxIc, w - m - is, 12, is, is);
        act.faroDescTv = act.tv("", 14, Main.TEXT, false);
        act.faroDescTv.setGravity(Gravity.RIGHT);
        act.place(card, act.faroDescTv, w * 0.36f, 58, w * 0.64f - m, 19);
        LinearLayout meta = new LinearLayout(act);
        meta.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.faroRainBox = new LinearLayout(act);
        act.faroRainBox.setGravity(Gravity.CENTER_VERTICAL);
        Faro.Icon ui = new Faro.Icon(act, Faro.I_UMBRELLA, Main.MUTED);
        act.faroRainBox.addView(ui, new LinearLayout.LayoutParams((int) (13 * act.s), (int) (13 * act.s)));
        act.faroRainTv = act.tv("", 12, Main.MUTED, false);
        act.faroRainTv.setPadding((int) (4 * act.s), 0, 0, 0);
        act.faroRainBox.addView(act.faroRainTv);
        meta.addView(act.faroRainBox);
        act.faroHumBox = new LinearLayout(act);
        act.faroHumBox.setGravity(Gravity.CENTER_VERTICAL);
        Faro.Icon di = new Faro.Icon(act, Faro.I_DROP, Main.MUTED);
        act.faroHumBox.addView(di, new LinearLayout.LayoutParams((int) (13 * act.s), (int) (13 * act.s)));
        act.faroHumTv = act.tv("", 12, Main.MUTED, false);
        act.faroHumTv.setPadding((int) (4 * act.s), 0, 0, 0);
        act.faroHumBox.addView(act.faroHumTv);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
        hlp.leftMargin = (int) (12 * act.s);
        meta.addView(act.faroHumBox, hlp);
        act.place(card, meta, w * 0.3f, 82, w * 0.7f - m, 18);
        // próximas horas
        float hy = Math.max(116, hh * 0.52f);
        act.faroHours = new LinearLayout(act);
        act.faroHours.setOrientation(LinearLayout.HORIZONTAL);
        act.faroHoursW = w - 2 * m + 8;
        act.place(card, act.faroHours, m - 4, hy, act.faroHoursW, Math.max(40, hh - hy - 10));
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
        renderFaroWx();
    }

    void renderFaroWx() {
        if (act.faroWxIc == null) return;
        Weather.Now n = act.weatherNow;
        act.faroHours.removeAllViews();
        if (n == null) {
            act.faroCityTv.setText(I18n.t("Clima"));
            act.faroTempTv.setText("--°");
            act.faroHiLoTv.setText(I18n.t(Double.isNaN(act.wLat) ? "Esperando la ubicación…" : "Cargando…"));
            act.faroDescTv.setText("");
            act.faroRainBox.setVisibility(View.GONE);
            act.faroHumBox.setVisibility(View.GONE);
            act.faroWxIc.set(Faro.I_CLOUD);
            return;
        }
        act.faroCityTv.setText(n.city != null && n.city.length() > 0 ? n.city : I18n.t("Clima"));
        act.faroTempTv.setText(act.tarjetas.deg(n.temp));
        Weather.Day d = n.today();
        act.faroHiLoTv.setText(d != null ? act.tarjetas.deg(d.hi) + " / " + act.tarjetas.deg(d.lo) : "");
        act.faroDescTv.setText(I18n.t(Weather.describe(n.code)));
        act.faroWxIc.set(Faro.weatherIcon(n.code, n.day));
        int rain = !n.hours.isEmpty() && n.hours.get(0).rain >= 0 ? n.hours.get(0).rain : d != null ? d.rain : -1;
        act.faroRainBox.setVisibility(rain >= 0 ? View.VISIBLE : View.GONE);
        if (rain >= 0) act.faroRainTv.setText(I18n.integer(rain) + "%");
        act.faroHumBox.setVisibility(n.humidity >= 0 ? View.VISIBLE : View.GONE);
        if (n.humidity >= 0) act.faroHumTv.setText(I18n.integer(n.humidity) + "%");
        int cols = Math.max(3, Math.min(6, (int) (act.faroHoursW / 48)));
        for (int i = 0; i < n.hours.size() && i < cols; i++) {
            Weather.Hour hr = n.hours.get(i);
            LinearLayout c = new LinearLayout(act);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER);
            TextView ht = act.tv(act.tarjetas.hourLabel(hr.hour), 11, Main.MUTED, false);
            ht.setGravity(Gravity.CENTER);
            c.addView(ht, new LinearLayout.LayoutParams(-1, -2));
            Faro.Icon ic = new Faro.Icon(act, Faro.weatherIcon(hr.code, hr.day), Main.TEXT);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams((int) (act.faroHrIc * act.s), (int) (act.faroHrIc * act.s));
            ilp.topMargin = (int) (act.faroHrGap * act.s);
            ilp.bottomMargin = (int) (act.faroHrGap * act.s);
            c.addView(ic, ilp);
            TextView tt = act.tv(act.tarjetas.deg(hr.temp), 13, Main.TEXT, true);
            tt.setGravity(Gravity.CENTER);
            c.addView(tt, new LinearLayout.LayoutParams(-1, -2));
            act.faroHours.addView(c, new LinearLayout.LayoutParams(0, -1, 1f));
        }
    }

    /** Próximos mantenimientos (los de Ajustes → Mantenimientos), del más urgente al más lejano. */
    void buildFaroMaint(float x, float y, float w, float hh) {
        FrameLayout card = faroCard(x, y, w, hh);
        act.place(card, act.tv("Mantenimientos", 13, Main.TEXT, true), 16, 12, w - 32, 18);
        act.faroMaintBox = new FrameLayout(act);
        act.faroMaintW = w - 24;
        act.faroMaintH = Math.max(32, hh - 38 - 6);
        act.place(card, act.faroMaintBox, 12, 38, act.faroMaintW, act.faroMaintH);
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(act.C_MAINT); } });
        renderFaroMaint();
    }

    void renderFaroMaint() {
        if (act.mgMaintTv != null) { act.mirageUi.renderMirageMaint(); return; }
        if (act.ckMaintBox != null) { act.cockpitUi.renderCockpitMaint(); return; }
        if (act.cdMaintBox != null) { act.cardsUi.renderCardsMaint(); return; }
        if (act.carbMaintBox != null) { act.carbonoUi.renderCarbMaint(); return; }
        if (act.faroMaintBox == null) return;
        act.faroMaintBox.removeAllViews();
        final List<org.json.JSONObject> l = act.mant.maint();
        List<double[]> items = new ArrayList<double[]>();   // {lo que falta, índice} (índice -1 = aceite)
        if (act.aceite.oilOn()) items.add(new double[]{(act.aceite.oilNextKm() - act.aceite.odoKm()) / Math.max(1, act.prefs.getFloat("oil_interval_km", 5000)), -1});
        for (int i = 0; i < l.size(); i++) items.add(new double[]{act.mant.taskFrac(l.get(i)), i});
        java.util.Collections.sort(items, new java.util.Comparator<double[]>() {
            public int compare(double[] a, double[] b) { return Double.compare(a[0], b[0]); }
        });
        if (items.isEmpty()) {
            LinearLayout e = new LinearLayout(act);
            e.setOrientation(LinearLayout.VERTICAL);
            e.setGravity(Gravity.CENTER);
            TextView t1 = act.tv("Sin mantenimientos programados", 13, Main.MUTED, false);
            t1.setGravity(Gravity.CENTER);
            e.addView(t1, new LinearLayout.LayoutParams(-1, -2));
            TextView t2 = act.tv("Toca para agregar uno", 12, Main.RED, true);
            t2.setGravity(Gravity.CENTER);
            t2.setPadding(0, (int) (6 * act.s), 0, 0);
            e.addView(t2, new LinearLayout.LayoutParams(-1, -2));
            act.place(act.faroMaintBox, e, 0, 0, act.faroMaintW, act.faroMaintH);
            return;
        }
        int fit = Math.max(1, (int) (act.faroMaintH / 31));
        float rowH = act.faroMaintH / fit, lw = Math.min(124, act.faroMaintW * 0.36f);
        for (int k = 0; k < items.size() && k < fit; k++) {
            double f = items.get(k)[0];
            final int idx = (int) items.get(k)[1];
            String name, left, ic;
            if (idx < 0) {
                float lk = act.aceite.oilNextKm() - act.aceite.odoKm();
                name = I18n.t("Cambio de aceite");
                left = Math.round(act.aceite.toUnit(lk)) <= 0 ? I18n.t("¡Ya toca!") : act.aceite.fmtDist(lk);
                ic = "water_drop";
            } else {
                org.json.JSONObject o = l.get(idx);
                name = act.mant.taskName(o);
                left = f <= 0 ? I18n.t("¡Ya toca!") : act.mant.taskLeftText(o);
                ic = act.mant.taskIcon(o);
            }
            int uc = Faro.urgency(f, Main.LIGHT);
            FrameLayout row = new FrameLayout(act);
            View bar = new View(act);
            bar.setBackground(act.round(uc, 2));
            act.place(row, bar, 4, rowH * 0.16f, 4, rowH * 0.68f);
            ImageView iv = act.icon(ic, 16);
            iv.setAlpha(0.85f);
            act.place(row, iv, 16, (rowH - 16) / 2, 16, 16);
            TextView nt = act.tv(name, 14, Main.TEXT, false);
            nt.setTypeface(Typeface.DEFAULT);
            act.place(row, nt, 40, (rowH - 18) / 2, act.faroMaintW - 40 - lw - 8, 18);
            TextView lt = act.tv(left, 13, f < 0.15 ? uc : Main.MUTED, f < 0.15);
            lt.setGravity(Gravity.RIGHT);
            act.place(row, lt, act.faroMaintW - lw - 4, (rowH - 17) / 2, lw, 17);
            act.place(act.faroMaintBox, row, 0, k * rowH, act.faroMaintW, rowH);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (idx < 0) act.aceite.oilMenu(); else act.mant.taskMenu(idx);
            }});
        }
    }

    /** Reproductor horizontal: anterior, reproducir y siguiente; carátula; canción y artista; la línea de tiempo. */
    void buildFaroPlayer(float x, float y, float w, float hh) {
        final FrameLayout card = faroCard(x, y, w, hh);
        float cy = hh / 2, x0 = 14;
        FrameLayout prev = faroIconBtn(Faro.I_PREV, 44, 22, 0), next = faroIconBtn(Faro.I_NEXT, 44, 22, 0);
        FrameLayout play = new FrameLayout(act);
        act.playIc = new ImageView(act);
        act.playIc.setImageBitmap(act.asset("ic/play_arrow.png"));
        act.playIc.setColorFilter(Main.TEXT);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int) (34 * act.s), (int) (34 * act.s));
        plp.gravity = Gravity.CENTER;
        play.addView(act.playIc, plp);
        act.place(card, prev, x0, cy - 22, 44, 44);
        act.place(card, play, x0 + 48, cy - 24, 48, 48);
        act.place(card, next, x0 + 100, cy - 22, 44, 44);
        float ax = x0 + 100 + 44 + 16, as = hh - 20;
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        act.playerArt.setTile(Main.LIGHT ? 0x14000000 : 0x1FFFFFFF);
        act.place(card, act.playerArt, ax, (hh - as) / 2, as, as);
        float tlW = Math.max(150, Math.min(460, w * 0.36f)), tlX = w - 18 - tlW;
        float tx = ax + as + 14, tw = Math.max(60, tlX - 20 - tx);
        act.trackTv = act.tv("Nada sonando", 16, Main.TEXT, true);
        act.place(card, act.trackTv, tx, cy - 20, tw, 20);
        act.artistTv = act.tv("Radio, Bluetooth o USB", 13, Main.MUTED, false);
        act.place(card, act.artistTv, tx, cy + 3, tw, 17);
        act.sourceTv = act.tv("", 10, Main.MUTED, true);
        act.place(card, act.sourceTv, tlX, cy - 18, tlW * 0.5f, 14);
        act.timePosTv = act.tv("", 12, Main.MUTED, false);
        act.timePosTv.setGravity(Gravity.RIGHT);
        act.place(card, act.timePosTv, tlX + tlW * 0.4f, cy - 19, tlW * 0.6f, 16);
        act.faroBar = new Faro.Timeline(act, act.s, Faro.track(Main.LIGHT), Main.TEXT);
        act.place(card, act.faroBar, tlX - 5, cy + 3, tlW + 10, 18);
        final View.OnClickListener goPrev = act.mediaClick(KeyEvent.KEYCODE_MEDIA_PREVIOUS), goNext = act.mediaClick(KeyEvent.KEYCODE_MEDIA_NEXT);
        prev.setOnClickListener(goPrev);
        play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        next.setOnClickListener(goNext);
        card.setOnTouchListener(new View.OnTouchListener() {
            float x0t, y0t;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0t = e.getX(); y0t = e.getY(); return false; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return false;
                float dx = e.getX() - x0t, dy = e.getY() - y0t;
                if (Math.abs(dx) < 50 * act.s || Math.abs(dx) < 2 * Math.abs(dy)) return false;
                MotionEvent c = MotionEvent.obtain(e);
                c.setAction(MotionEvent.ACTION_CANCEL);
                v.onTouchEvent(c);
                c.recycle();
                (dx < 0 ? goNext : goPrev).onClick(v);
                return true;
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.showPlayerDiag(); return true; } });
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.openMusicApp(); } });
        act.exportarBt.renderTrack();
    }

    /** Barra de apps compacta y centrada: cada función en un recuadro redondeado; las apps con su propio ícono. */
    void buildFaroDock() {
        final int n = act.dockCount;
        int isz = act.prefs.getInt("dock_icon_size", 1);
        float ik = isz == 0 ? 0.86f : isz >= 2 ? 1.12f : 1f;   // 2.36: Muy grande y Enorme = Grande aquí
        float pillH = act.premPillH;
        // centrada en el reproductor y sin pasarse de sus bordes: crece desde el centro hacia los lados
        float areaX = faroPlX, areaW = faroPlW;
        float itemW = Math.min(act.vertical ? 66 : 62, (areaW - 16) / n), pillW = itemW * n + 16;
        float px = areaX + (areaW - pillW) / 2, py = act.dockTop;
        View bg = new View(act);
        bg.setBackground(new Faro.Card(Main.LIGHT, Math.min(20, pillH * 0.36f) * act.s, 8 * act.s, act.s));
        act.place(act.board, bg, px - 8, py - 8, pillW + 16, pillH + 16);
        float tsz = Math.min(Math.min(itemW - 14, pillH - 12) * ik, pillH - 6);
        final boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
        for (int i = 0; i < n; i++) {
            final int idx = i;
            String t = act.barra.dockTarget(i);
            Drawable appIc = t.startsWith("app:") ? act.barra.appIcon(t.substring(4)) : appStyle ? act.barra.fnAppIcon(t.substring(3)) : null;
            FrameLayout b = new FrameLayout(act);
            View inner;
            if (appIc != null) {
                ImageView iv = new ImageView(act);
                iv.setImageDrawable(appIc);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                inner = iv;
            } else {
                String id = t.startsWith("fn:") ? t.substring(3) : act.barra.dockDefault(i);
                FrameLayout tile = new FrameLayout(act);
                GradientDrawable d = act.round(Faro.tile(Main.LIGHT), tsz * 0.26f);
                if (Main.LIGHT) d.setStroke(Math.max(1, (int) act.s), 0x14000000);
                tile.setBackground(d);
                View g;
                float gs;
                if ("apps".equals(id)) { g = new Faro.Icon(act, Faro.I_APPS, Faro.pillIcon(Main.LIGHT)); gs = tsz * 0.52f; }
                else {
                    ImageView iv = act.icon(act.barra.dockFn(id)[2], tsz * 0.5f);
                    iv.setColorFilter(Faro.pillIcon(Main.LIGHT));
                    g = iv;
                    gs = tsz * 0.5f;
                }
                FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams((int) (gs * act.s), (int) (gs * act.s));
                glp.gravity = Gravity.CENTER;
                tile.addView(g, glp);
                inner = tile;
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (tsz * act.s), (int) (tsz * act.s));
            lp.gravity = Gravity.CENTER;
            b.addView(inner, lp);
            act.place(act.board, b, px + 8 + itemW * i, py, itemW, pillH);
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.runDock(idx); } });
            b.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.carbonoUi.dockMenu(idx, null); return true; } });
        }
    }

    /**
     * Arriba del mapa: buscador discreto a la izquierda (con la navegación integrada abre «Ir a…»; si no, la app de
     * navegación) y, a la derecha, centrar (zoom automático) y acercar/alejar. Sin GPS el buscador muestra el estado.
     */
    void buildFaroMapTop(FrameLayout card) {
        FrameLayout box = new FrameLayout(act);
        act.place(card, box, 0, 0, act.mapW, act.mapH);
        LinearLayout pill = new LinearLayout(act);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pd = act.round(Main.LIGHT ? 0xF2FFFFFF : 0xEB1C1E23, 12);
        if (Main.LIGHT) pd.setStroke(Math.max(1, (int) act.s), 0x14000000);
        pill.setBackground(pd);
        pill.setPadding((int) (12 * act.s), 0, (int) (12 * act.s), 0);
        act.faroPillIc = new Faro.Icon(act, Faro.I_SEARCH, Main.TEXT);
        pill.addView(act.faroPillIc, new LinearLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s)));
        act.faroPillTv = act.tv("", 14, Main.TEXT, false);
        act.faroPillTv.setPadding((int) (10 * act.s), 0, 0, 0);
        pill.addView(act.faroPillTv, new LinearLayout.LayoutParams(0, -2, 1f));
        float pw = Math.min(250, Math.max(140, act.mapW - 12 - 12 - 40 - 12));
        act.place(box, pill, 12, 12, pw, 40);
        pill.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (act.liveMap == null || !act.liveMap.hasFix()) { act.tarjetas.fixGps(); return; }
            if ("internal".equals(act.prefs.getString("nav_app", null))) act.carbonoUi.openNavSearch(); else act.carbonoUi.openNavApp();
        }});
        pill.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("nav_app", "Navegación"); return true; } });
        // centrar + acercar / alejar
        FrameLayout loc = faroIconBtn(Faro.I_LOCATE, 40, 19, Main.LIGHT ? 0xF2FFFFFF : 0xEB1C1E23);
        act.place(box, loc, act.mapW - 12 - 40, 12, 40, 40);
        loc.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.autoZoom(); } });
        LinearLayout zc = new LinearLayout(act);
        zc.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable zd = act.round(Main.LIGHT ? 0xF2FFFFFF : 0xEB1C1E23, 12);
        if (Main.LIGHT) zd.setStroke(Math.max(1, (int) act.s), 0x14000000);
        zc.setBackground(zd);
        FrameLayout zin = faroIconBtn(Faro.I_PLUS, 40, 18, 0), zout = faroIconBtn(Faro.I_MINUS, 40, 18, 0);
        zc.addView(zin, new LinearLayout.LayoutParams((int) (40 * act.s), (int) (42 * act.s)));
        zc.addView(zout, new LinearLayout.LayoutParams((int) (40 * act.s), (int) (42 * act.s)));
        act.place(box, zc, act.mapW - 12 - 40, 60, 40, 84);
        zin.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.zoomBy(1); } });
        zout.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (act.liveMap != null) act.liveMap.zoomBy(-1); } });
        if (act.mapH < 200) zc.setVisibility(View.GONE);
        act.mapTagTv = act.tv("", 13, Main.TEXT, true);   // no se muestra: el estado del GPS va en el buscador
        act.navSearchBtn = null;
        act.mapTagBox = box;
    }

    /** Faro: botón de Android Auto / CarPlay en un recuadro neutro con borde fino; el acento solo en el ícono. */
    void faroProj(View b, boolean accentIcon) {
        if (Main.LIGHT && b.getBackground() instanceof GradientDrawable) ((GradientDrawable) b.getBackground()).setStroke(Math.max(1, (int) act.s), 0x14000000);
        if (b instanceof LinearLayout && ((LinearLayout) b).getChildAt(0) instanceof ImageView) {
            ImageView ic = (ImageView) ((LinearLayout) b).getChildAt(0);
            if (accentIcon) ic.setColorFilter(Main.RED); else ic.setColorFilter(Main.TEXT);
        }
    }

    /** El texto del buscador: el estado del GPS mientras no hay ubicación; luego «Ir a…» o «Navegar». */
    void updateFaroPill() {
        if (act.faroPillTv == null) return;
        boolean fix = act.liveMap != null && act.liveMap.hasFix();
        if (!fix) {
            act.faroPillTv.setText(act.mapTagTv != null ? act.mapTagTv.getText() : "");
            act.faroPillTv.setTextColor(Main.MUTED);
            act.faroPillIc.set(Faro.I_LOCATE);
        } else {
            act.faroPillTv.setText(I18n.t("internal".equals(act.prefs.getString("nav_app", null)) ? "Ir a…" : "Navegar"));
            act.faroPillTv.setTextColor(Prem.cards() || Prem.cockpit() ? Main.MUTED : Main.TEXT);   // Premium Cards: la ciudad arriba, esto debajo
            act.faroPillIc.set(Faro.I_SEARCH);
        }
    }
}
