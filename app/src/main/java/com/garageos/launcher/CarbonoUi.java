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
final class CarbonoUi {
    final Main act;

    CarbonoUi(Main act) { this.act = act; }

    /** Caja del tamaño del mapa donde flotan el reproductor y el clima de Carbono (solo mientras se arma). */
    FrameLayout carbOv;
    final List<View> carbOvViews = new ArrayList<View>();

    /** Tarjeta de Carbono dentro de la caja flotante del mapa (coordenadas del tablero). */
    FrameLayout carbOvCard(float x, float y, float w, float hh) {
        if (carbOv == null) return act.faroUi.faroCard(x, y, w, hh);
        float m = 8;
        FrameLayout outer = new FrameLayout(act);
        outer.setBackground(new Faro.Card(Main.LIGHT, 18 * act.s, m * act.s, act.s));
        act.place(carbOv, outer, x - act.mapX - m, y - act.mapY - m, w + 2 * m, hh + 2 * m);
        FrameLayout inner = new FrameLayout(act);
        act.place(outer, inner, m, m, w, hh);
        carbOvViews.add(outer);
        return inner;
    }

    /**
     * Flechita sobre el reproductor y el clima de Carbono: los esconde hacia abajo para ver todo el mapa (como la de
     * Android Auto y CarPlay en los otros temas). Tocar o deslizar la flechita los muestra o esconde; deslizar el
     * reproductor hacia abajo también los esconde. Se recuerda («carb_ov_open»).
     */
    void buildCarbOvHandle() {
        final FrameLayout handle = new FrameLayout(act);
        handle.setBackground(act.round(Faro.glass(Main.LIGHT), 11));
        final ImageView chev = act.icon("chevron_right", 18);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams((int) (18 * act.s), (int) (18 * act.s));
        clp.gravity = Gravity.CENTER;
        handle.addView(chev, clp);
        act.place(carbOv, handle, (act.mapW - 64) / 2, act.cbOvY - act.mapY - 32, 64, 24);
        final float shift = (act.cbOvH + 14) * act.s;
        final List<View> moving = new ArrayList<View>(carbOvViews);
        moving.add(handle);
        final boolean open0 = act.prefs.getBoolean("carb_ov_open", true);
        for (View v : moving) v.setTranslationY(open0 ? 0 : shift);
        chev.setRotation(open0 ? 90 : -90);
        // #68: lo que tapan abajo el reproductor, el clima y la flechita (abiertos / plegados), para el carro «Abajo»
        final float coverOpen = (act.cbOvH + 12 + 32) * act.s, coverShut = coverOpen - shift;
        if (act.liveMap != null) act.liveMap.setBottomCover(open0 ? coverOpen : coverShut);
        act.carbSetOpen = new Runnable[2];
        for (int k = 0; k < 2; k++) {
            final boolean show = k == 0;
            act.carbSetOpen[k] = new Runnable() { public void run() {
                act.prefs.edit().putBoolean("carb_ov_open", show).apply();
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
                boolean isOpen = act.prefs.getBoolean("carb_ov_open", true);
                if (d < -12 * act.s) act.carbSetOpen[0].run();
                else if (d > 12 * act.s) act.carbSetOpen[1].run();
                else act.carbSetOpen[isOpen ? 1 : 0].run();
                return true;
            }
        });
    }
    float carbMaintW, carbMaintH;

    void carbMetrics() {
        float W0 = act.auroraUi.premW(), H = act.boardH, m = 12;
        act.premHeadH = 0;
        act.premWide = false;
        act.cbTopH = 38;
        float top = 8 + act.cbTopH + 6;
        boolean wx = act.prefs.getBoolean("weather_on", true);
        if (act.vertical) {
            act.premPillH = act.noDock ? 0 : 66;
            act.cbDockX = m; act.cbDockW = W0 - 2 * m; act.cbDockH = act.premPillH; act.cbDockY = H - m - act.cbDockH;
            act.dockTop = act.noDock ? H : act.cbDockY;
            act.cbVX = m; act.cbVY = top; act.cbVW = W0 - 2 * m; act.cbVH = act.shortVertical ? 268 : 332;
            float bottom = act.noDock ? H - m : act.cbDockY - m;
            act.cbOvH = act.showPlayer || wx ? (act.shortVertical ? 126 : 134) : 0;
            act.mapX = m; act.mapY = act.cbVY + act.cbVH + m; act.mapW = W0 - 2 * m;
            act.mapH = Math.max(120, bottom - act.mapY);
            act.cbOvY = act.mapY + act.mapH - 12 - act.cbOvH;
            float gap = 10, rowW = act.mapW - 24;
            act.cbPlX = act.mapX + 12; act.cbPlW = !wx ? rowW : !act.showPlayer ? 0 : (rowW - gap) * 0.58f;
            act.cbWxX = act.cbPlX + (act.cbPlW > 0 ? act.cbPlW + gap : 0); act.cbWxW = wx ? act.mapX + 12 + rowW - act.cbWxX : 0;
        } else {
            act.premPillH = act.noDock ? 0 : 62;
            // 2.42 (#91, carros con el volante a la derecha): la píldora de apps puede ir al borde derecho
            boolean dockR = !act.noDock && "right".equals(act.prefs.getString("carb_dock", "left"));
            act.cbDockW = act.premPillH; act.cbDockX = dockR ? W0 - m - act.cbDockW : m;
            act.cbVX = act.noDock || dockR ? m : m + act.cbDockW + m; act.cbVY = top; act.cbVW = 392 + Math.min(110, Math.max(0, act.ex) / 4f); act.cbVH = H - m - top;
            int n = Math.max(1, act.dockCount);
            act.cbDockH = Math.min(H - top - m, n * 58 + 16);
            act.cbDockY = top + (H - top - m - act.cbDockH) / 2;
            act.dockTop = H;
            act.mapX = act.cbVX + act.cbVW + m; act.mapY = top; act.mapW = (dockR ? act.cbDockX - m : W0 - m) - act.mapX; act.mapH = H - m - top;
            act.cbOvH = act.showPlayer || wx ? 126 : 0;
            act.cbOvY = act.mapY + act.mapH - 12 - act.cbOvH;
            float gap = 10, rowW = act.mapW - 24;
            act.cbPlX = act.mapX + 12; act.cbPlW = !wx ? rowW : !act.showPlayer ? 0 : (rowW - gap) * 0.6f;
            act.cbWxX = act.cbPlX + (act.cbPlW > 0 ? act.cbPlW + gap : 0); act.cbWxW = wx ? act.mapX + 12 + rowW - act.cbWxX : 0;
        }
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
    }

    void buildCarbono() {
        act.premHeadViews.clear();
        act.faroGauge = null; act.faroBar = null; act.faroWxIc = null; act.faroMaintBox = null; act.faroPillTv = null; act.faroPillIc = null;
        act.carbMaintBox = null;
        act.carbSetOpen = null;
        buildCarbTop();
        // en claro, el área del mapa con la misma sombra que las tarjetas (el mapa la tapa por dentro)
        if (Main.LIGHT) {
            View sh = new View(act);
            sh.setBackground(new Faro.Card(true, 22 * act.s, 8 * act.s, act.s));
            act.place(act.board, sh, act.mapX - 8, act.mapY - 8, act.mapW + 16, act.mapH + 16);
        }
        act.tarjetas.buildAaCard();
        buildCarbVehicle();
        // el reproductor y el clima flotan sobre el mapa dentro de una caja del tamaño del mapa: al esconderlos bajan y
        // quedan recortados por su borde (la caja no toma toques: el mapa sigue respondiendo)
        carbOv = new FrameLayout(act);
        act.place(act.board, carbOv, act.mapX, act.mapY, act.mapW, act.mapH);
        carbOvViews.clear();
        if (act.cbPlW > 0) buildCarbPlayer(act.cbPlX, act.cbOvY, act.cbPlW, act.cbOvH);
        else { act.trackTv = null; act.artistTv = null; act.sourceTv = null; act.timePosTv = null; act.playerArt = null; act.playIc = null; }
        if (act.cbWxW > 0) buildCarbWeather(act.cbWxX, act.cbOvY, act.cbWxW, act.cbOvH);
        else { act.faroWxIc = null; act.panelWx = null; }
        if (act.cbOvH > 0) buildCarbOvHandle();
        act.carbOvLive = carbOv;
        carbOv = null;
        if (act.carbOvLive != null && ((act.centerPager != null && act.centerPager.page() == 1) || (act.liveMap != null && act.liveMap.isExploring()))) {
            act.carbOvLive.setAlpha(0f);
            act.carbOvLive.setVisibility(View.INVISIBLE);
        }
        if (!act.noDock) buildCarbDock();
        act.aceite.updateOilBadge();
    }

    /** Píldora de Android Auto o CarPlay para la barra de arriba (el nombre de la app elegida, chiquito, debajo). */
    LinearLayout carbProj(String ic, String title, boolean accent) {
        LinearLayout b = new LinearLayout(act);
        b.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable d = act.round(Faro.tile(Main.LIGHT), act.cbTopH / 2);
        d.setStroke(Math.max(1, (int) act.s), Main.LIGHT ? 0x14000000 : 0x14FFFFFF);
        b.setBackground(d);
        b.setPadding((int) (12 * act.s), 0, (int) (14 * act.s), 0);
        ImageView pic = act.icon(ic, 20);
        pic.setColorFilter(accent ? Main.RED : Main.TEXT);
        b.addView(pic, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (9 * act.s), 0, 0, 0);
        TextView t = act.tv(title, 13, Main.TEXT, true);
        col.addView(t);
        TextView sub = act.tv("", 10, Main.MUTED, false);
        sub.setPadding(0, (int) (2 * act.s), 0, 0);
        sub.setMaxWidth((int) (118 * act.s));
        col.addView(sub);
        b.addView(col, new LinearLayout.LayoutParams(-2, -2));
        b.setTag(sub);
        return b;
    }

    /** Barra de arriba: Wi-Fi y Bluetooth, Android Auto y CarPlay a la izquierda; la hora y la fecha y Ajustes a la derecha. */
    void buildCarbTop() {
        float W0 = act.auroraUi.premW(), x = 12, w = W0 - 24, y = 8;
        act.topSpeedTv = null; act.topOilTv = null; act.topIconName = null; act.weatherBox = null;
        act.topNavPill = null; act.topNavIc = null; act.topNavDistTv = null;
        act.greetTv = act.tv("", 13, Main.MUTED, false);   // no se muestra (el reloj lo actualiza)
        LinearLayout left = new LinearLayout(act);
        left.setGravity(Gravity.CENTER_VERTICAL);
        act.wifiIc = null;
        act.btIc = null;
        if (act.prefs.getBoolean("status_icons", true)) {
            act.wifiIc = act.statusIcon(left, "wifi", new Runnable() { public void run() { act.toggleWifi(); } },
                new Runnable() { public void run() { act.openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { act.openSystemSettings(); } }); } });
            act.btIc = act.statusIcon(left, "bluetooth", new Runnable() { public void run() { act.toggleBt(); } },
                new Runnable() { public void run() {
                    if (act.clwBt) act.inicioPred.openSlot(1);
                    else act.openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { act.inicioPred.openSlot(1); } });
                } });
        }
        act.place(act.board, left, x, y, w * 0.3f, act.cbTopH);
        // Android Auto y CarPlay: siempre a la vista en la barra, centrados sobre la tarjeta del vehículo en horizontal
        LinearLayout proj = new LinearLayout(act);
        proj.setGravity(act.vertical ? Gravity.LEFT | Gravity.CENTER_VERTICAL : Gravity.CENTER);
        String cm = act.prefs.getString("conn_buttons", "both");
        act.aaBtnTv = null; act.aaSubTv = null; act.cpSubTv = null;
        if ("both".equals(cm) || "aa".equals(cm)) {
            LinearLayout aa = carbProj("navigation", "Android Auto", true);
            act.aaBtnTv = (TextView) aa.getTag();
            act.aaSubTv = act.aaBtnTv;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) (act.cbTopH * act.s));
            proj.addView(aa, lp);
            aa.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.inicioPred.openAndroidAuto(); } });
            aa.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.chooseConnection(null); return true; } });
        }
        if ("both".equals(cm) || "cp".equals(cm)) {
            LinearLayout cp = carbProj("phone_iphone", "CarPlay", false);
            act.cpSubTv = (TextView) cp.getTag();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) (act.cbTopH * act.s));
            lp.leftMargin = (int) (8 * act.s);
            proj.addView(cp, lp);
            cp.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openCarPlay(); } });
            cp.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.inicioPred.pickFor("carplay", "CarPlay"); return true; } });
        }
        float icEnd = x + left.getChildCount() * 36 + 8;
        if (act.vertical) act.place(act.board, proj, icEnd, y, w * 0.64f - icEnd, act.cbTopH);
        else {
            float px0 = Math.max(act.cbVX, icEnd), px1 = act.cbVX + act.cbVW;
            act.place(act.board, proj, px0, y, px1 - px0, act.cbTopH);
        }

        LinearLayout right = new LinearLayout(act);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.addCarData(right);
        act.timeTv = act.tv("", 20, Main.TEXT, true);
        right.addView(act.timeTv);
        act.dateTv = act.tv("", 13, Main.MUTED, false);
        act.dateTv.setPadding((int) (10 * act.s), 0, (int) (4 * act.s), 0);
        right.addView(act.dateTv);
        act.premTopRow = right;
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
        act.place(act.board, right, x + w * 0.36f, y, w * 0.64f, act.cbTopH);
    }

    /**
     * Tarjeta del vehículo. Horizontal: el velocímetro a la izquierda y el carro grande a la derecha, con los dos
     * mantenimientos más cercanos abajo a todo el ancho. Vertical: velocímetro, mantenimientos uno sobre otro y el carro.
     */
    void buildCarbVehicle() {
        float w = act.cbVW, hh = act.cbVH, in = 16;
        FrameLayout card = act.faroUi.faroCard(act.cbVX, act.cbVY, w, hh);
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 13, Main.MUTED, true);   // no se muestra
        act.chipTv = null;
        act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null;
        act.carGauge = null; act.mapGauge = null; act.faroGauge = null;
        String col = Carbono.car(act.prefs.getString("carb_car", "silver"));
        // el carro «sale» de la tarjeta: su parte de atrás queda cortada por el borde de arriba
        final float CUT = 0.2f;
        float speedH = act.carSpeed ? 84 : 0, mh, mx, my, mw, sx, sy, sw, cw, chF, carCx;
        boolean stack;
        if (act.vertical) {
            // izquierda: velocidad arriba y los dos mantenimientos abajo; derecha: el carro
            chF = (hh - 6) / (1 - CUT);
            cw = chF * Carbono.CAR_ASPECT;
            float colW = cw + 2 * in;
            carCx = w - colW / 2;
            mx = in; mw = w - colW - in; mh = Math.min(124, hh * 0.42f); my = hh - in - mh;
            sx = in; sy = in; sw = mw;
            if (!act.carSpeed) { mh = hh - 2 * in; my = in; }
            stack = false;
        } else {
            mh = Math.max(98, Math.min(116, hh * 0.21f));
            my = hh - in - mh; mx = in; mw = w - 2 * in;
            sy = my - 10 - speedH; sx = in + 4; sw = w - 2 * in;
            float vis = sy - 4;
            chF = vis / (1 - CUT);
            cw = Math.min(w * 0.66f, chF * Carbono.CAR_ASPECT);
            chF = cw / Carbono.CAR_ASPECT;
            carCx = w / 2;
            stack = false;
        }
        Carbono.Car car = new Carbono.Car(act, col, Main.LIGHT);
        float vw = cw * (1 + 2 * Carbono.SH_X * 0.75f), vh = chF * (1 + 2 * Carbono.SH_Y * 0.75f);
        float top = -chF * CUT;
        act.place(card, car, carCx - vw / 2, top - (vh - chF) / 2, vw, vh);
        car.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(Main.C_VEHICLE); } });
        car.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { chooseCarbCar(); return true; } });
        // velocímetro digital: «Velocidad» (y el GPS/OBD) y el número grande con su unidad
        if (act.carSpeed) {
            LinearLayout lab = new LinearLayout(act);
            lab.setGravity(Gravity.CENTER_VERTICAL);
            lab.addView(act.tv("Velocidad", 14, Main.MUTED, false));
            act.gpsDot = new View(act);
            act.gpsDot.setBackground(act.round(Main.MUTED, 4));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams((int) (7 * act.s), (int) (7 * act.s));
            dlp.leftMargin = (int) (12 * act.s);
            lab.addView(act.gpsDot, dlp);
            act.gpsTv = act.tv("GPS", 11, Main.MUTED, false);
            act.gpsTv.setPadding((int) (5 * act.s), 0, 0, 0);
            lab.addView(act.gpsTv);
            act.place(card, lab, sx, sy, sw, 20);
            LinearLayout num = new LinearLayout(act);
            num.setGravity(Gravity.BOTTOM);
            act.speedTv = act.tv("0", 58, Main.TEXT, false);
            act.speedTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            act.speedTv.setIncludeFontPadding(false);
            num.addView(act.speedTv);
            TextView unit = act.tv(act.tarjetas.useMph() ? "mph" : "km/h", 17, Main.MUTED, false);
            unit.setPadding((int) (8 * act.s), 0, 0, (int) (8 * act.s));
            num.addView(unit);
            act.place(card, num, sx - 3, sy + 22, sw, 62);
            // revoluciones del escáner a la derecha de la velocidad (Ajustes → «Revoluciones junto al velocímetro»);
            // solo si queda ancho para no pisar el número (con 3 cifras y la unidad ocupa ~150)
            if (sw >= 270) {
                act.carbRpm = new Carbono.Rpm(act, act.s, Main.TEXT, Main.MUTED, Main.LIGHT);
                act.place(card, act.carbRpm, sx + sw - 104, sy + 2, 100, 82);
                act.showRpm();
            }
        } else {
            act.speedTv = act.tv("0", 12, Main.TEXT, true);   // no se muestra
            act.gpsDot = new View(act);
            act.gpsTv = act.tv("GPS", 11, Main.MUTED, false);
        }
        act.carbMaintBox = new FrameLayout(act);
        carbMaintW = mw; carbMaintH = mh;
        act.carbMaintBox.setTag(stack ? "v" : "h");
        act.place(card, act.carbMaintBox, mx, my, mw, mh);
        renderCarbMaint();
    }

    /** Elegir el color del carro de Carbono (presión larga sobre el carro o Ajustes → Personalización). */
    void chooseCarbCar() {
        final String[] cols = Carbono.CAR_COLORS;
        String[] names = new String[cols.length];
        for (int i = 0; i < cols.length; i++) names[i] = I18n.t(Carbono.CAR_NAMES[i]);
        int sel = Math.max(0, java.util.Arrays.asList(cols).indexOf(Carbono.car(act.prefs.getString("carb_car", "silver"))));
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Color del carro"))
            .setSingleChoiceItems(names, sel, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int which) {
                d.dismiss();
                act.prefs.edit().putString("carb_car", cols[which]).apply();
                act.rebuild();
                if (act.settingsView != null) act.showSettings(act.settingsCat);
            }})
            .show();
    }

    /** Los dos mantenimientos más cercanos (aceite + los de Ajustes → Mantenimientos), del más urgente al siguiente. */
    void renderCarbMaint() {
        if (act.carbMaintBox == null) return;
        act.carbMaintBox.removeAllViews();
        final List<org.json.JSONObject> l = act.mant.maint();
        List<double[]> items = new ArrayList<double[]>();   // {lo que falta, índice} (índice -1 = aceite)
        if (act.aceite.oilOn()) items.add(new double[]{(act.aceite.oilNextKm() - act.aceite.odoKm()) / Math.max(1, act.prefs.getFloat("oil_interval_km", 5000)), -1});
        for (int i = 0; i < l.size(); i++) items.add(new double[]{act.mant.taskFrac(l.get(i)), i});
        java.util.Collections.sort(items, new java.util.Comparator<double[]>() {
            public int compare(double[] a, double[] b) { return Double.compare(a[0], b[0]); }
        });
        boolean stack = "v".equals(act.carbMaintBox.getTag());
        float gap = 10, cw = stack ? carbMaintW : (carbMaintW - gap) / 2, ch = stack ? (carbMaintH - gap) / 2 : carbMaintH;
        for (int k = 0; k < 2; k++) {
            float x = stack ? 0 : k * (cw + gap), y = stack ? k * (ch + gap) : 0;
            if (k >= items.size()) {
                // sin mantenimiento (o solo uno): una tarjeta para agregar
                FrameLayout e = carbInset();
                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER);
                TextView t1 = act.tv(k == 0 ? "Sin mantenimientos programados" : "Próximo mantenimiento", 12, Main.MUTED, false);
                t1.setGravity(Gravity.CENTER);
                t1.setSingleLine(false);
                t1.setMaxLines(2);
                col.addView(t1, new LinearLayout.LayoutParams(-1, -2));
                TextView t2 = act.tv("Toca para agregar uno", 12, Main.RED, true);
                t2.setGravity(Gravity.CENTER);
                t2.setPadding(0, (int) (6 * act.s), 0, 0);
                col.addView(t2, new LinearLayout.LayoutParams(-1, -2));
                act.place(e, col, 8, 0, cw - 16, ch);
                act.place(act.carbMaintBox, e, x, y, cw, ch);
                e.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.showSettings(Main.C_MAINT); } });
                continue;
            }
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
            FrameLayout c = carbInset();
            float p = 12;
            ImageView iv = act.icon(ic, 20);
            iv.setColorFilter(Main.TEXT);
            iv.setAlpha(0.9f);
            act.place(c, iv, p, p, 20, 20);
            View dot = new View(act);
            dot.setBackground(act.round(uc, 4));
            act.place(c, dot, cw - p - 8, p + 6, 8, 8);
            TextView nt = act.tv(name, 14, Main.TEXT, true);
            nt.setSingleLine(false);
            nt.setMaxLines(ch >= 100 ? 2 : 1);
            float ny = p + 20 + 8, nh = ch >= 100 ? 36 : 18;
            act.place(c, nt, p, ny, cw - 2 * p, nh);
            TextView lt = act.tv(left, 12, f < 0.15 ? uc : Main.MUTED, f < 0.15);
            act.place(c, lt, p, ch - p - 8 - 16, cw - 2 * p, 16);
            // barra de lo que falta (llena = recién hecho; vacía = ya toca)
            View bg = new View(act);
            bg.setBackground(act.round(Faro.track(Main.LIGHT), 2));
            act.place(c, bg, p, ch - p - 4, cw - 2 * p, 4);
            View fg = new View(act);
            fg.setBackground(act.round(uc, 2));
            float fr = (float) Math.max(0.04, Math.min(1, f));
            act.place(c, fg, p, ch - p - 4, (cw - 2 * p) * fr, 4);
            act.place(act.carbMaintBox, c, x, y, cw, ch);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (idx < 0) act.aceite.oilMenu(); else act.mant.taskMenu(idx); } });
        }
    }

    /** Recuadro interior de Carbono (mantenimientos): un poco más claro que la tarjeta, con borde fino. */
    FrameLayout carbInset() {
        FrameLayout f = new FrameLayout(act);
        GradientDrawable d = act.round(Carbono.inset(Main.LIGHT), 16);
        d.setStroke(Math.max(1, (int) act.s), Carbono.insetEdge(Main.LIGHT));
        f.setBackground(d);
        return f;
    }

    /**
     * Reproductor (flota sobre el mapa en horizontal): carátula, canción y artista arriba; anterior, reproducir y
     * siguiente con la línea de tiempo abajo. Deslizar a los lados cambia de canción; presión larga = diagnóstico.
     */
    void buildCarbPlayer(float x, float y, float w, float hh) {
        final FrameLayout card = carbOvCard(x, y, w, hh);
        float p = 12, as = Math.min(56, hh * 0.46f);
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        act.playerArt.setTile(Main.LIGHT ? 0x14000000 : 0x1FFFFFFF);
        act.place(card, act.playerArt, p, p, as, as);
        float tx = p + as + 12, tw = w - tx - p;
        act.trackTv = act.tv("Nada sonando", 15, Main.TEXT, true);
        act.place(card, act.trackTv, tx, p + as / 2 - 19, tw, 19);
        act.artistTv = act.tv("Radio, Bluetooth o USB", 12, Main.MUTED, false);
        act.place(card, act.artistTv, tx, p + as / 2 + 3, tw, 16);
        act.sourceTv = act.tv("", 10, Main.MUTED, true);   // no se muestra: no hay espacio para la fuente
        float cy = p + as + (hh - p - as) / 2;
        FrameLayout prev = act.faroUi.faroIconBtn(Faro.I_PREV, 38, 20, 0), next = act.faroUi.faroIconBtn(Faro.I_NEXT, 38, 20, 0);
        FrameLayout play = new FrameLayout(act);
        GradientDrawable pd = new GradientDrawable();
        pd.setShape(GradientDrawable.OVAL);
        pd.setColor(Main.LIGHT ? 0xFF1C1E23 : 0xFFF2F3F5);
        play.setBackground(pd);
        act.playIc = new ImageView(act);
        act.playIc.setImageBitmap(act.asset("ic/play_arrow.png"));
        act.playIc.setColorFilter(Main.LIGHT ? 0xFFFFFFFF : 0xFF15171B);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int) (24 * act.s), (int) (24 * act.s));
        plp.gravity = Gravity.CENTER;
        play.addView(act.playIc, plp);
        act.place(card, prev, p - 4, cy - 19, 38, 38);
        act.place(card, play, p + 36, cy - 20, 40, 40);
        act.place(card, next, p + 80, cy - 19, 38, 38);
        float tlX = p + 128, tlW = w - tlX - p;
        act.timePosTv = act.tv("", 11, Main.MUTED, false);
        act.timePosTv.setGravity(Gravity.RIGHT);
        act.place(card, act.timePosTv, tlX, cy - 17, tlW, 14);
        act.faroBar = new Faro.Timeline(act, act.s, Faro.track(Main.LIGHT), Main.TEXT);
        act.place(card, act.faroBar, tlX - 5, cy - 1, tlW + 10, 18);
        if (tlW < 60) { act.timePosTv.setVisibility(View.GONE); act.faroBar.setVisibility(View.GONE); }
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
                if (dy > 40 * act.s && dy > 2 * Math.abs(dx) && act.carbSetOpen != null) {
                    MotionEvent c = MotionEvent.obtain(e);
                    c.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(c);
                    c.recycle();
                    act.carbSetOpen[1].run();
                    return true;
                }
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
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openMusicApp(); } });
        act.exportarBt.renderTrack();
    }

    /** Clima compacto: ciudad y máx/mín arriba, temperatura con su ícono y estado, y las próximas horas abajo. */
    void buildCarbWeather(float x, float y, float w, float hh) {
        FrameLayout card = carbOvCard(x, y, w, hh);
        float m = 12;
        act.faroCityTv = act.tv("Clima", 12, Main.MUTED, true);
        act.place(card, act.faroCityTv, m, 10, w * 0.6f - m, 16);
        act.faroHiLoTv = act.tv("", 11, Main.MUTED, false);
        act.faroHiLoTv.setGravity(Gravity.RIGHT);
        Main.fitText(act.faroHiLoTv, 0.8f);
        // empieza después de «Clima» (o la ciudad corta) para que quepa «Esperando la ubicación…»
        act.place(card, act.faroHiLoTv, Math.min(w * 0.5f, m + 46), 11, w - Math.min(w * 0.5f, m + 46) - m, 15);
        act.faroTempTv = act.tv("--°", 32, Main.TEXT, false);
        act.faroTempTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        act.place(card, act.faroTempTv, m - 2, 28, Math.min(90, w * 0.42f), 38);
        float is = 26;
        act.faroWxIc = new Faro.Icon(act, Faro.I_CLOUD, Main.TEXT);
        act.faroWxIc.setStroke(1.35f);
        float ix = m + Math.min(84, w * 0.40f);
        act.place(card, act.faroWxIc, ix, 33, is, is);
        act.faroDescTv = act.tv("", 12, Main.TEXT, false);
        act.place(card, act.faroDescTv, ix + is + 8, 39, Math.max(10, w - (ix + is + 8) - m), 16);
        // lluvia y humedad no caben: van ocultas (renderFaroWx las sigue llenando)
        LinearLayout hidden = new LinearLayout(act);
        hidden.setVisibility(View.GONE);
        act.faroRainBox = new LinearLayout(act);
        act.faroRainTv = act.tv("", 11, Main.MUTED, false);
        act.faroRainBox.addView(act.faroRainTv);
        act.faroHumBox = new LinearLayout(act);
        act.faroHumTv = act.tv("", 11, Main.MUTED, false);
        act.faroHumBox.addView(act.faroHumTv);
        hidden.addView(act.faroRainBox);
        hidden.addView(act.faroHumBox);
        card.addView(hidden);
        float hy = 66;
        act.faroHours = new LinearLayout(act);
        act.faroHours.setOrientation(LinearLayout.HORIZONTAL);
        act.faroHoursW = w - 2 * m + 8;
        act.place(card, act.faroHours, m - 4, hy, act.faroHoursW, Math.max(30, hh - hy - 6));
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
        act.faroHrIc = 16; act.faroHrGap = 3;
        act.faroUi.renderFaroWx();
    }

    /**
     * Barra de apps tipo píldora: vertical a la izquierda en horizontal y abajo en vertical. Si no caben todas, se
     * desliza (hacia abajo o hacia los lados).
     */
    void buildCarbDock() {
        final int n = act.dockCount;
        int isz = act.prefs.getInt("dock_icon_size", 1);
        float ik = isz == 0 ? 0.86f : isz >= 2 ? 1.12f : 1f;   // 2.36: Muy grande y Enorme = Grande aquí
        boolean vert = !act.vertical;
        float thick = act.premPillH, item = vert ? 58 : Math.max(60, Math.min(84, (act.cbDockW - 16) / Math.max(1, n)));
        View bg = new View(act);
        bg.setBackground(new Faro.Card(Main.LIGHT, thick / 2 * act.s, 8 * act.s, act.s));
        act.place(act.board, bg, act.cbDockX - 8, act.cbDockY - 8, act.cbDockW + 16, act.cbDockH + 16);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(vert ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        list.setGravity(Gravity.CENTER);
        float tsz = Math.min(thick - 16, item - 12) * ik;
        tsz = Math.min(tsz, thick - 8);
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
                View g;
                float gs;
                if ("apps".equals(id)) { g = new Faro.Icon(act, Faro.I_APPS, Faro.pillIcon(Main.LIGHT)); gs = tsz * 0.52f; }
                else {
                    ImageView iv = act.icon(act.barra.dockFn(id)[2], tsz * 0.54f);
                    iv.setColorFilter(Faro.pillIcon(Main.LIGHT));
                    g = iv;
                    gs = tsz * 0.54f;
                }
                FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams((int) (gs * act.s), (int) (gs * act.s));
                glp.gravity = Gravity.CENTER;
                tile.addView(g, glp);
                inner = tile;
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (tsz * act.s), (int) (tsz * act.s));
            lp.gravity = Gravity.CENTER;
            b.addView(inner, lp);
            list.addView(b, vert ? new LinearLayout.LayoutParams((int) (thick * act.s), (int) (item * act.s))
                : new LinearLayout.LayoutParams((int) (item * act.s), (int) (thick * act.s)));
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { runDock(idx); } });
            b.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { dockMenu(idx, null); return true; } });
        }
        float content = n * item;
        float pad = 8;
        if (vert) {
            android.widget.ScrollView sv = new android.widget.ScrollView(act);
            sv.setVerticalScrollBarEnabled(false);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sv.setFillViewport(true);
            sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
            act.place(act.board, sv, act.cbDockX, act.cbDockY + pad, act.cbDockW, act.cbDockH - 2 * pad);
            if (content <= act.cbDockH - 2 * pad) list.setMinimumHeight((int) ((act.cbDockH - 2 * pad) * act.s));
        } else {
            android.widget.HorizontalScrollView sv = new android.widget.HorizontalScrollView(act);
            sv.setHorizontalScrollBarEnabled(false);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sv.setFillViewport(true);
            sv.addView(list, new FrameLayout.LayoutParams(-2, -1));
            act.place(act.board, sv, act.cbDockX + pad, act.cbDockY, act.cbDockW - 2 * pad, act.cbDockH);
            if (content <= act.cbDockW - 2 * pad) list.setMinimumWidth((int) ((act.cbDockW - 2 * pad) * act.s));
        }
    }

    /** Barra de arriba: saludo (o la hora con «Solo mapa»), íconos, «Solo mapa» y Ajustes. */
    void buildPremiumTop() {
        float W0 = act.auroraUi.premW();
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        act.greetTv = act.tv("", 16, Main.SOFT, false);
        act.greetTv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openSettings(); } });
        if (act.mapOnly || Prem.cob()) {
            // sin cabecera: la hora y la fecha vuelven a la barra de arriba, como en el inicio de siempre
            // (Cobalto no tiene hora grande: siempre va aquí)
            row.setBaselineAligned(true);
            row.setGravity(Gravity.NO_GRAVITY);
            act.timeTv = act.tv("", 30, Main.TEXT, true);
            act.dateTv = act.tv("", 14, Main.RED, true);
            act.dateTv.setPadding((int) (12 * act.s), 0, 0, 0);
            row.addView(act.timeTv);
            row.addView(act.dateTv);
            if (act.vertical) act.dateTv.setVisibility(View.GONE);
        } else row.addView(act.greetTv);
        act.topSpeedTv = null;   // con «Solo mapa» la velocidad va en el velocímetro del mapa
        act.topOilTv = null;
        act.topIconName = null;
        if (act.mapOnly && act.oilHome) {
            act.topOilTv = act.tv("", 13, Main.TEXT, true);
            act.topOilTv.setBackground(act.auroraUi.glass(12));
            act.topOilTv.setPadding((int) (10 * act.s), (int) (4 * act.s), (int) (12 * act.s), (int) (4 * act.s));
            act.mant.setTopIcon("water_drop");
            act.topOilTv.setCompoundDrawablePadding((int) (6 * act.s));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, -2);
            olp.leftMargin = (int) (14 * act.s);
            row.addView(act.topOilTv, olp);
            act.topOilTv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.mant.badgeMenu(); } });
        }
        LinearLayout pill = new LinearLayout(act);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(act.auroraUi.glass(14));
        pill.setPadding((int) (8 * act.s), (int) (4 * act.s), (int) (11 * act.s), (int) (4 * act.s));
        FrameLayout pIcBox = new FrameLayout(act);
        pIcBox.setBackground(act.round(Main.RED, 8));
        act.topNavIc = new Nav.ManeuverView(act);
        pIcBox.addView(act.topNavIc, new FrameLayout.LayoutParams(-1, -1));
        pill.addView(pIcBox, new LinearLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s)));
        act.topNavDistTv = act.tv("", 13, Main.TEXT, true);
        act.topNavDistTv.setPadding((int) (7 * act.s), 0, 0, 0);
        pill.addView(act.topNavDistTv);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.leftMargin = (int) (12 * act.s);
        plp.gravity = Gravity.CENTER_VERTICAL;
        pill.setVisibility(View.GONE);
        pill.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openNavMenu(); } });
        act.topNavPill = pill;
        row.addView(pill, plp);
        act.placeWrap(act.board, row, 24, act.mapOnly ? 10 : 20);
        act.premTopRow = row;

        LinearLayout right = new LinearLayout(act);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.wifiIc = null;
        act.btIc = null;
        act.addCarData(right);
        if (act.prefs.getBoolean("status_icons", true)) {
            LinearLayout st = new LinearLayout(act);
            st.setGravity(Gravity.CENTER_VERTICAL);
            st.setPadding(0, 0, (int) (4 * act.s), 0);
            act.wifiIc = act.statusIcon(st, "wifi", new Runnable() { public void run() { act.toggleWifi(); } },
                new Runnable() { public void run() { act.openSettingsPage(Settings.ACTION_WIFI_SETTINGS, new Runnable() { public void run() { act.openSystemSettings(); } }); } });
            act.btIc = act.statusIcon(st, "bluetooth", new Runnable() { public void run() { act.toggleBt(); } },
                new Runnable() { public void run() {
                    if (act.clwBt) act.inicioPred.openSlot(1);
                    else act.openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, new Runnable() { public void run() { act.inicioPred.openSlot(1); } });
                } });
            right.addView(st);
        }
        // el clima de arriba solo con «Solo mapa» (con la cabecera ya tiene su tarjeta)
        act.weatherBox = null;
        if (act.mapOnly) {
            act.weatherBox = new LinearLayout(act);
            act.weatherBox.setGravity(Gravity.CENTER_VERTICAL);
            act.weatherIc = act.icon("cloud", 20);
            act.weatherBox.addView(act.weatherIc, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
            act.weatherTv = act.tv("", 15, Main.TEXT, true);
            act.weatherTv.setPadding((int) (6 * act.s), 0, 0, 0);
            act.weatherBox.addView(act.weatherTv);
            act.weatherCityTv = act.tv("", 13, Main.MUTED, false);
            act.weatherCityTv.setPadding((int) (6 * act.s), 0, (int) (8 * act.s), 0);
            act.weatherBox.addView(act.weatherCityTv);
            if (act.vertical) act.weatherCityTv.setVisibility(View.GONE);
            act.weatherBox.setVisibility(View.GONE);
            act.weatherBox.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
            right.addView(act.weatherBox);
        }
        float bx = W0 - 60;   // Ajustes; a su izquierda «Solo mapa» y, sin barra, Apps
        View gear = act.circleIcon("settings", 40, 22, 0);
        gear.setBackground(act.auroraUi.glass(20));
        act.place(act.board, gear, bx, 12, 40, 40);
        gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.openSettings(); } });
        if (!Prem.cob()) {
            bx -= 50;
            FrameLayout tg = new FrameLayout(act);
            tg.setBackground(act.auroraUi.glass(20));
            Aurora.Corners cr = new Aurora.Corners(act, Main.ICON, 2.2f * act.s);
            cr.inward = act.mapOnly;
            tg.addView(cr, new FrameLayout.LayoutParams(-1, -1));
            act.place(act.board, tg, bx, 12, 40, 40);
            tg.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.auroraUi.toggleMapOnly(); } });
        }
        if (act.noDock) {
            bx -= 50;
            View appsBtn = act.circleIcon("apps", 40, 22, 0);
            appsBtn.setBackground(act.auroraUi.glass(20));
            act.place(act.board, appsBtn, bx, 12, 40, 40);
            appsBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.cajon.openDrawer(); } });
        }
        act.place(act.board, right, bx - 10 - 560, 16, 560, 32);
    }

    /** Con «Solo mapa» no hay tarjetas: la velocidad y el GPS se siguen calculando (para la de arriba) sin mostrarse. */
    void premiumDetached() {
        act.speedTv = act.tv("0", 12, Main.TEXT, true);
        act.gpsTv = act.tv("", 10, Main.MUTED, false);
        act.gpsDot = new View(act);
        act.carTv = null;
        act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null;
        act.trackTv = null; act.artistTv = null; act.sourceTv = null; act.timePosTv = null; act.playerArt = null; act.playIc = null;
        act.aceite.updateOilBadge();
    }

    /** Cabecera: hora grande con la fecha en el acento, y las tarjetas de música, vehículo y clima. */
    void buildPremiumHeader() {
        act.premHeadViews.clear();
        float cw = act.auroraUi.premW() - 32, y = act.premHeadY, gap = 12;
        boolean wxOn = act.prefs.getBoolean("weather_on", true);
        int k = wxOn ? 3 : 2;
        act.timeTv = act.tv("", act.vertical ? 54 : 56, Main.TEXT, true);
        act.dateTv = act.tv("", 17, Main.RED, true);
        act.dateTv.setPadding((int) (2 * act.s), (int) (6 * act.s), 0, 0);
        LinearLayout clock = new LinearLayout(act);
        clock.setOrientation(LinearLayout.VERTICAL);
        clock.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        clock.addView(act.timeTv);
        clock.addView(act.dateTv);
        act.premHeadViews.add(clock);
        float wy, wh, wW, wx0;
        if (act.premWide) {
            // columna izquierda: la hora, la música a lo ancho y debajo el vehículo y el clima
            float colW = act.premColW, bottom = act.dockTop - (act.noDock ? 16 : 12), wy0 = y + 96;
            float rowH = (bottom - wy0 - gap) / 2;
            act.place(act.board, clock, 24, y, colW - 8, 88);
            buildPremMusic(16, wy0, colW, rowH);
            float hw = wxOn ? (colW - gap) / 2 : colW;
            buildPremCar(16, wy0 + rowH + gap, hw, rowH);
            if (wxOn) buildPremWeather(16 + hw + gap, wy0 + rowH + gap, hw, rowH);
            return;
        }
        if (act.vertical) {
            act.place(act.board, clock, 24, y, cw - 16, 92);
            wy = y + 100;
            wh = act.shortVertical ? 150 : 172;
            wW = (cw - (k - 1) * gap) / k;
            wx0 = 16;
        } else {
            wh = act.premHeadH;
            wW = Math.min(240, 188 + Math.max(0, act.ex) / 6f);
            if (k == 2) wW = Math.min(260, wW + 30);
            wx0 = 16 + cw - k * wW - (k - 1) * gap;
            wy = y;
            act.place(act.board, clock, 24, y, wx0 - 24 - gap, wh);
        }
        float x = wx0;
        buildPremMusic(x, wy, wW, wh);
        x += wW + gap;
        buildPremCar(x, wy, wW, wh);
        x += wW + gap;
        if (wxOn) buildPremWeather(x, wy, wW, wh);
    }

    void buildPremMusic(float x, float y, float w, float hh) {
        final FrameLayout card = new FrameLayout(act);
        card.setBackground(act.auroraUi.glass(18));
        act.place(act.board, card, x, y, w, hh);
        act.premHeadViews.add(card);
        float m = 14;
        act.placeWrap(card, act.tv("Música", 11, Main.MUTED, true), m, 12);
        act.sourceTv = act.tv("", 10, Main.RED, true);
        act.sourceTv.setGravity(Gravity.RIGHT);
        act.sourceTv.setPadding(0, 0, (int) (4 * act.s), 0);
        act.place(card, act.sourceTv, w * 0.38f, 12, w * 0.62f - m + 4, 16);
        // horizontal: carátula un poco más chica para dejar aire entre la línea de tiempo y los botones
        float A = act.vertical ? Math.min(hh * 0.46f, w * 0.36f) : Math.min(hh * 0.39f, w * 0.34f), ay = act.vertical ? 32 : 30;
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        // carátula cuadrada con esquinas redondas y el avance alrededor con la misma forma (como la referencia)
        act.playerArt.setSquare(Main.LIGHT ? 0x1F000000 : 0x2EFFFFFF, Main.LIGHT ? 0x14000000 : 0x1AFFFFFF);
        act.place(card, act.playerArt, m, ay, A, A);
        float tx = m + A + 10, tw = w - tx - m + 2;
        act.trackTv = act.tv("Nada sonando", 14, Main.TEXT, true);
        act.place(card, act.trackTv, tx, ay + A * 0.5f - 21, tw, 20);
        act.artistTv = act.tv("Radio, Bluetooth o USB", 11, Main.MUTED, false);
        Main.fitText(act.artistTv, 0.75f);
        act.place(card, act.artistTv, tx, ay + A * 0.5f + 3, tw, 16);
        act.timePosTv = act.tv("", 10, Main.MUTED, false);   // no se muestra: el avance va en el anillo de la carátula
        float rowTop = ay + A + (act.vertical ? 2 : 10), rowH = hh - rowTop - (act.vertical ? 6 : 8), ps = Math.min(40, rowH), bs = ps;
        float cx = w / 2, ry = rowTop + (rowH - ps) / 2, sp = Math.min(14, (w - 3 * ps) / 4);
        final View prev = act.circleIcon("skip_previous", bs, bs * 0.58f, 0), next = act.circleIcon("skip_next", bs, bs * 0.58f, 0);
        prev.setBackground(act.round(Prem.soft(Main.LIGHT), bs / 2));
        next.setBackground(act.round(Prem.soft(Main.LIGHT), bs / 2));
        View play = act.circleIcon("play_arrow", ps, ps * 0.52f, Main.RED);
        act.place(card, prev, cx - ps / 2 - sp - bs, ry, bs, bs);
        act.place(card, play, cx - ps / 2, ry, ps, ps);
        act.place(card, next, cx + ps / 2 + sp, ry, bs, bs);
        act.playIc = (ImageView) ((FrameLayout) play).getChildAt(0);
        final View.OnClickListener goPrev = act.mediaClick(KeyEvent.KEYCODE_MEDIA_PREVIOUS), goNext = act.mediaClick(KeyEvent.KEYCODE_MEDIA_NEXT);
        prev.setOnClickListener(goPrev);
        play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        next.setOnClickListener(goNext);
        // deslizar sobre la tarjeta: ← siguiente canción, → anterior (igual que el reproductor de siempre)
        card.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getX(); y0 = e.getY(); return false; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return false;
                float dx = e.getX() - x0, dy = e.getY() - y0;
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
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openMusicApp(); } });
        act.exportarBt.renderTrack();
    }

    void buildPremCar(float x, float y, float w, float hh) {
        FrameLayout card = new FrameLayout(act);
        card.setBackground(act.auroraUi.glass(18));
        act.place(act.board, card, x, y, w, hh);
        act.premHeadViews.add(card);
        float m = 14;
        // velocímetro elegido en Pantalla de inicio: digital (número) o analógico / mixto (el aro de iGARAGE)
        final int speedo = act.carSpeed ? act.prefs.getInt("speedo", 0) : 0;
        float stripH = 34, stripY = hh - stripH - 8;
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 11, Main.MUTED, true);
        LinearLayout g = new LinearLayout(act);
        g.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.gpsDot = new View(act);
        act.gpsDot.setBackground(act.round(Main.MUTED, 4));
        g.addView(act.gpsDot, new LinearLayout.LayoutParams((int) (7 * act.s), (int) (7 * act.s)));
        act.gpsTv = act.tv("GPS", 10, Main.MUTED, false);
        act.gpsTv.setPadding((int) (5 * act.s), 0, 0, 0);
        g.addView(act.gpsTv);
        LinearLayout sv = new LinearLayout(act);
        sv.setBaselineAligned(true);
        act.speedTv = act.tv("0", act.oilHome ? 44 : 54, Main.TEXT, true);
        TextView unit = act.tv(act.tarjetas.useMph() ? "mph" : "km/h", 13, Main.MUTED, false);
        unit.setPadding((int) (6 * act.s), 0, 0, 0);
        sv.addView(act.speedTv);
        sv.addView(unit);
        act.carGauge = null;
        if (speedo > 0) {
            // el aro ocupa la tarjeta (sin el nombre, que no cabría); el GPS queda como un punto en la esquina
            float gb = act.oilHome ? stripY - 2 : hh - 6;
            act.carGauge = new Gauge(act, act.s);
            act.carGauge.setColors(Main.RED, Main.TEXT, Main.SOFT);
            act.carGauge.setUnit(act.tarjetas.useMph());
            act.carGauge.setNumber(speedo == 2);
            act.carGauge.setCompact(true);
            act.place(card, act.carGauge, 6, 6, w - 12, gb - 6);
            act.gpsTv.setVisibility(View.GONE);
            act.place(card, g, w - 22, 12, 12, 12);
        } else {
            act.place(card, act.carTv, m, 12, w - 2 * m - 70, 16);
            act.place(card, g, w - m - 100, 12, 100, 16);
            if (act.oilHome) act.placeWrap(card, sv, m, 34 + Math.max(0, (stripY - 34 - 50) / 2));
            else act.placeWrap(card, sv, m, 34 + Math.max(0, (hh - 34 - 64) / 2));
        }
        if (!act.carSpeed) {
            // carros sin GPS: la foto del vehículo (o su ícono) en lugar de la velocidad
            sv.setVisibility(View.GONE);
            g.setVisibility(View.GONE);
            Bitmap photo = CarPhoto.load(act);
            float pw = w - 2 * m + 8, ph = hh - 34 - 10;
            if (photo != null) {
                ImageView car = new ImageView(act);
                boolean cut = false;
                try { cut = CarPhoto.hasTransparency(photo); } catch (Throwable ignored) { Guard.soft(ignored); }
                if (cut) car.setImageBitmap(photo);
                else car.setImageBitmap(CarPhoto.cardCrop(photo, (int) (pw * act.s), (int) (ph * act.s), 12 * act.s));
                car.setScaleType(ImageView.ScaleType.FIT_CENTER);
                act.place(card, car, m - 4, 34, pw, ph);
            } else {
                ImageView ic = act.icon("directions_car", 56);
                ic.setAlpha(0.4f);
                act.place(card, ic, (w - 56) / 2, 34 + (ph - 56) / 2, 56, 56);
            }
        }
        if (act.oilHome) premOilStrip(card, m - 4, stripY, w - 2 * m + 8, stripH);
        else { act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null; }
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (act.oilHome) act.mant.badgeMenu(); else act.showSettings(Main.C_VEHICLE);
        }});
    }

    /** Mantenimiento más próximo dentro de la tarjeta del vehículo: ícono, nombre, lo que falta y la barra. */
    void premOilStrip(FrameLayout card, float x, float y, float w, float h) {
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(act.round(Prem.soft(Main.LIGHT), 11));
        col.setPadding((int) (9 * act.s), (int) (5 * act.s), (int) (9 * act.s), (int) (6 * act.s));
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = act.icon("water_drop", 13);
        ic.setAlpha(0.75f);
        row.addView(ic, new LinearLayout.LayoutParams((int) (13 * act.s), (int) (13 * act.s)));
        TextView t = act.tv("Aceite", 11, Main.MUTED, false);
        t.setPadding((int) (5 * act.s), 0, (int) (5 * act.s), 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        act.oilLblTv = t;
        act.oilIc = ic;
        act.oilValTv = act.tv("", 12, Main.TEXT, true);
        row.addView(act.oilValTv, new LinearLayout.LayoutParams(-2, -2));
        col.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout bar = new FrameLayout(act);
        act.oilBarBg = bar;
        bar.setBackground(act.round(Main.LIGHT ? 0x1F000000 : 0x29FFFFFF, 2));
        act.oilBar = new View(act);
        bar.addView(act.oilBar, new FrameLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, (int) (3 * act.s));
        blp.topMargin = (int) (3 * act.s);
        col.addView(bar, blp);
        act.place(card, col, x, y, w, h);
        col.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.mant.badgeMenu(); } });
        act.aceite.updateOilBadge();
    }

    void buildPremWeather(float x, float y, float w, float hh) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(act.auroraUi.glass(18));
        card.setPadding((int) (10 * act.s), (int) (12 * act.s), (int) (10 * act.s), (int) (8 * act.s));
        act.place(act.board, card, x, y, w, hh);
        act.premHeadViews.add(card);
        TextView wl = act.tv("Clima", 11, Main.MUTED, true);
        wl.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(wl);
        float is = hh >= 170 ? 46 : 40;
        act.panelWxIc = act.icon("cloud", is);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams((int) (is * act.s), (int) (is * act.s));
        ilp.topMargin = (int) ((hh >= 170 ? 10 : 6) * act.s);
        card.addView(act.panelWxIc, ilp);
        act.panelWxTemp = act.tv("--°", hh >= 170 ? 30 : 26, Main.TEXT, true);
        act.panelWxTemp.setPadding(0, (int) (4 * act.s), 0, 0);
        act.panelWxTemp.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(act.panelWxTemp);
        act.panelWxDesc = act.tv("Clima", 12, Main.TEXT, false);
        act.panelWxDesc.setPadding(0, (int) (4 * act.s), 0, 0);
        act.panelWxDesc.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(act.panelWxDesc);
        act.panelWxHiLo = act.tv("", 11, Main.MUTED, false);
        act.panelWxHiLo.setPadding(0, (int) (3 * act.s), 0, 0);
        act.panelWxHiLo.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(act.panelWxHiLo);
        act.panelWxHours = null;
        act.panelWx = card;
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
        act.tarjetas.showPanelWeather();
    }

    /** Barra de apps tipo píldora, centrada, con los íconos sin círculos (mismos botones y menús que la barra normal). */
    void buildPremiumDock() {
        final int n = act.dockCount;
        int isz = act.prefs.getInt("dock_icon_size", 1);
        float ik = isz == 0 ? 0.82f : isz >= 2 ? 1.2f : 1f;   // 2.36: Muy grande y Enorme = Grande aquí
        float W0 = act.auroraUi.premW(), avail = W0 - 32, pillH = act.premPillH;
        float itemW = Math.min(act.vertical ? 80 : 84, (avail - 24) / n), pillW = itemW * n + 24;
        float px = (W0 - pillW) / 2, py = act.dockTop;
        View bg = new View(act);
        GradientDrawable d = act.round(Prem.pill(Main.LIGHT), pillH / 2);
        d.setStroke(Math.max(1, (int) act.s), Prem.pillEdge(Main.LIGHT));
        bg.setBackground(d);
        act.place(act.board, bg, px, py, pillW, pillH);
        float ic = Math.min(itemW - 18, 30 * ik);
        final boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
        for (int i = 0; i < n; i++) {
            final int idx = i;
            String t = act.barra.dockTarget(i);
            Drawable appIc = t.startsWith("app:") ? act.barra.appIcon(t.substring(4)) : appStyle ? act.barra.fnAppIcon(t.substring(3)) : null;
            FrameLayout b = new FrameLayout(act);
            ImageView iv;
            float sz = ic;
            if (appIc != null) {
                iv = new ImageView(act);
                iv.setImageDrawable(appIc);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                sz = Math.min(itemW - 14, ic * 1.18f);
            } else {
                String id = t.startsWith("fn:") ? t.substring(3) : act.barra.dockDefault(i);
                iv = act.icon(act.barra.dockFn(id)[2], ic);
                iv.setColorFilter(Prem.pillIcon(Main.LIGHT));
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (sz * act.s), (int) (sz * act.s));
            lp.gravity = Gravity.CENTER;
            b.addView(iv, lp);
            act.place(act.board, b, px + 12 + itemW * i, py, itemW, pillH);
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { runDock(idx); } });
            b.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { dockMenu(idx, null); return true; } });
        }
    }

    // ── galería premium en Personalización ──

    /** id del tema premium o null para quitarlo. */
    void applyPremium(String id) {
        if (id != null && !Prem.known(id)) id = null;
        SharedPreferences.Editor e = act.prefs.edit();
        if (id != null) e.putString("premium_theme", id); else e.remove("premium_theme");
        e.apply();
        act.rebuild();
        act.showSettings(Main.C_STYLE);
        if (id != null) act.toast(I18n.t("Tema aplicado:") + " " + I18n.t(Prem.name(id)));
        else act.toast("Tema premium quitado");
    }

    /** iGARAGE: abre la app «iGarage Studio» (el diseñador); al guardar, el tema vuelve por ThemeImport. */
    void designTheme() {
        if (!ThemeStudio.open(act)) act.toast("Instala iGarage Studio (la app para diseñar temas) o importa un archivo .json");
    }

    /** iGARAGE: importar un tema .json hecho en el Diseñador de temas (en el PC o en el celular). */
    void importTheme() {
        if (!ThemeStudio.pick(act)) act.toast("Este Android no tiene selector de archivos");
    }

    /** iGARAGE: hay un tema propio nuevo guardado: su color de acento y aplicarlo. */
    void customThemeSaved() {
        act.customRev = Custom.rev;
        act.prefs.edit().putInt("accent", Custom.accent).apply();
        act.applyAccent();
        applyPremium(Custom.ID);
    }

    /** iGARAGE: iGarage Studio envió un tema (ThemeImport ya lo guardó y lo dejó puesto): rehacer el inicio. */
    void customThemeArrived() {
        act.customRev = Custom.rev;
        if (!Custom.ID.equals(act.prefs.getString("premium_theme", null))) return;
        act.applyAccent();
        act.rebuild();
        act.toast(I18n.t("Tema aplicado:") + " " + Custom.name);
    }

    /** Temas premium (2.42): en cuadrícula, 2 por fila (3 con la vista vertical, que es alta), una miniatura por tema. */
    void premiumGallery(LinearLayout body, boolean portrait) {
        // iGARAGE: todos los temas vienen incluidos; arriba, los botones para subir o diseñar un tema propio
        LinearLayout up = new LinearLayout(act);
        up.setGravity(Gravity.CENTER_VERTICAL);
        up.setBackground(act.round(Main.CARD, 16));
        int up9 = (int) (12 * act.s);
        up.setPadding(up9, up9, up9, up9);
        TextView upT = act.tv("Todos los temas están incluidos. Diseña el tuyo en iGarage Studio y súbelo aquí.", 13, Main.TEXT, false);
        Personalizacion.multiLine(upT);
        up.addView(upT, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView upB = act.tv("Subir tema", 14, 0xFFFFFFFF, true);
        upB.setText(upB.getText() + " ");
        upB.setEllipsize(null);
        upB.setGravity(Gravity.CENTER);
        upB.setBackground(act.round(Main.RED, 18));
        upB.setPadding((int) (18 * act.s), (int) (10 * act.s), (int) (18 * act.s), (int) (10 * act.s));
        upB.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { importTheme(); } });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-2, -2);
        ulp.leftMargin = (int) (10 * act.s);
        up.addView(upB, ulp);
        TextView dsB = act.tv("Diseñar tema", 14, Main.TEXT, true);
        dsB.setText(dsB.getText() + " ");
        dsB.setEllipsize(null);
        dsB.setGravity(Gravity.CENTER);
        dsB.setBackground(act.round(Main.BTN, 18));
        dsB.setPadding((int) (18 * act.s), (int) (10 * act.s), (int) (18 * act.s), (int) (10 * act.s));
        dsB.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { designTheme(); } });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.leftMargin = (int) (8 * act.s);
        up.addView(dsB, dlp);
        LinearLayout.LayoutParams uplp = new LinearLayout.LayoutParams(-1, -2);
        uplp.bottomMargin = (int) (12 * act.s);
        body.addView(up, uplp);
        int perRow = portrait ? 3 : 2;
        float gap = 12;
        LinearLayout rowL = null;
        for (int k = 0; k < Prem.IDS.length; k++) {
            if (k % perRow == 0) {
                rowL = new LinearLayout(act);
                rowL.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.bottomMargin = (int) (gap * act.s);
                body.addView(rowL, rlp);
            }
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (k % perRow != perRow - 1) clp.rightMargin = (int) (gap * act.s);
            rowL.addView(premiumCell(portrait, Prem.IDS[k]), clp);
        }
        // la última fila incompleta: celdas vacías para que las tarjetas no se estiren
        int rest = Prem.IDS.length % perRow;
        if (rest > 0 && rowL != null) for (int k = rest; k < perRow; k++) {
            // alto MATCH_PARENT como las tarjetas: si una celda de la fila tiene alto fijo, LinearLayout toma ese alto
            // para toda la fila (1 px) y la última tarjeta queda cortada (2.46: Mirage Glass quedó sola en la fila 4)
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (k != perRow - 1) clp.rightMargin = (int) (gap * act.s);
            rowL.addView(new View(act), clp);
        }
    }

    View premiumThumb(String id, boolean portrait, boolean light, boolean sel) {
        if (Cobalto.ID.equals(id)) { Cobalto.Thumb t = new Cobalto.Thumb(act, act.s, portrait, light); t.selected = sel; return t; }
        if (Faro.ID.equals(id)) { Faro.Thumb t = new Faro.Thumb(act, act.s, portrait, light); t.selected = sel; return t; }
        if (Carbono.ID.equals(id)) { Carbono.Thumb t = new Carbono.Thumb(act, act.s, portrait, light); t.selected = sel; return t; }
        if (Prem.cardsId(id)) { Cards.Thumb t = new Cards.Thumb(act, act.s, portrait, light); t.as = id; t.selected = sel; return t; }
        if (Cockpit.ID.equals(id)) { Cockpit.Thumb t = new Cockpit.Thumb(act, act.s, portrait, light); t.selected = sel; return t; }
        if (Mirage.ID.equals(id)) { Mirage.Thumb t = new Mirage.Thumb(act, act.s, portrait, light); t.selected = sel; return t; }
        Aurora.Thumb t = new Aurora.Thumb(act, act.s, portrait, light); t.selected = sel; return t;
    }

    /** Una tarjeta de tema premium: la miniatura en el modo de la pantalla (con su selector Oscuro | Claro), el nombre,
     *  la descripción corta («Ver más» la abre completa) y el botón. */
    View premiumCell(final boolean portrait, final String id) {
        final boolean unlocked = act.auroraUi.premiumUnlocked(id), inUse = act.auroraUi.premiumActive() && id.equals(act.prefs.getString("premium_theme", null));
        final boolean free = Prem.free(id);
        LinearLayout cell = new LinearLayout(act);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setBackground(act.round(inUse ? Main.RED_DARK : Main.CARD, 16));
        int cp = (int) (9 * act.s);
        cell.setPadding(cp, cp, cp, (int) (11 * act.s));
        final boolean flip = act.styleFlip.contains(id), light = flip ? !Main.LIGHT : Main.LIGHT;
        FrameLayout tb = new FrameLayout(act);
        tb.addView(premiumThumb(id, portrait, light, inUse && !flip), new FrameLayout.LayoutParams(-1, -2));
        // selector chiquito para ver el otro modo (el tema sigue el modo claro u oscuro de Apariencia)
        LinearLayout chip = new LinearLayout(act);
        chip.setBackground(act.round(0xAA000000, 12));
        int c2 = (int) (2 * act.s);
        chip.setPadding(c2, c2, c2, c2);
        for (int i = 0; i < 2; i++) {
            boolean on = (i == 1) == light;
            TextView o = act.tv(i == 0 ? "Oscuro" : "Claro", 10.5f, on ? Color.WHITE : 0xFFDDDDDD, on);
            o.setText(o.getText() + " ");
            o.setEllipsize(null);
            o.setPadding((int) (8 * act.s), (int) (3 * act.s), (int) (6 * act.s), (int) (3 * act.s));
            if (on) o.setBackground(act.round(Main.RED, 10));
            chip.addView(o);
        }
        chip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (!act.styleFlip.remove(id)) act.styleFlip.add(id);
            act.showSettings(Main.C_STYLE);
        }});
        FrameLayout.LayoutParams chlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        chlp.rightMargin = chlp.bottomMargin = (int) (6 * act.s);
        tb.addView(chip, chlp);
        cell.addView(tb, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout nameRow = new LinearLayout(act);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.setPadding((int) (2 * act.s), (int) (9 * act.s), (int) (2 * act.s), 0);
        TextView nm = act.tv(Prem.name(id), 15, Main.TEXT, true);
        nameRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
        TextView badge = act.tv(inUse ? "En uso" : "Incluido", 11, inUse ? 0xFFFFFFFF : Main.RED, true);
        badge.setBackground(inUse ? act.round(Main.RED, 10) : act.round(Main.RED_DARK, 10));
        badge.setPadding((int) (8 * act.s), (int) (2 * act.s), (int) (8 * act.s), (int) (2 * act.s));
        nameRow.addView(badge);
        cell.addView(nameRow);
        TextView ds = act.tv(Prem.desc(id), 11.5f, Main.MUTED, false);
        ds.setSingleLine(false);
        ds.setMaxLines(2);
        ds.setEllipsize(TextUtils.TruncateAt.END);
        ds.setLineSpacing(2 * act.s, 1f);
        ds.setPadding((int) (2 * act.s), (int) (4 * act.s), (int) (2 * act.s), 0);
        cell.addView(ds);
        LinearLayout br = new LinearLayout(act);
        br.setGravity(Gravity.CENTER_VERTICAL);
        br.setPadding(0, (int) (9 * act.s), 0, 0);
        final boolean mine = Custom.ID.equals(id), empty = mine && !Custom.loaded;
        TextView btn = act.tv(!unlocked ? "Desbloquear" : inUse ? "Quitar" : empty ? "Diseñar" : "Aplicar", 13, inUse ? Main.TEXT : 0xFFFFFFFF, true);
        btn.setText(btn.getText() + " ");   // en negrita la última letra se recortaba
        btn.setEllipsize(null);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(act.round(inUse ? Main.BTN : Main.RED, 16));
        btn.setPadding((int) (15 * act.s), (int) (7 * act.s), (int) (15 * act.s), (int) (7 * act.s));
        br.addView(btn);
        TextView more = act.tv(mine ? (empty ? "Importar" : "Editar") : "Ver más", 12, Main.SOFT, false);
        more.setPadding((int) (12 * act.s), (int) (8 * act.s), (int) (8 * act.s), (int) (8 * act.s));
        br.addView(more);
        if (mine && !empty) {
            TextView imp = act.tv("Importar", 12, Main.SOFT, false);
            imp.setPadding((int) (8 * act.s), (int) (8 * act.s), (int) (8 * act.s), (int) (8 * act.s));
            imp.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { importTheme(); } });
            br.addView(imp);
        }
        cell.addView(br);
        View.OnClickListener onTap = new View.OnClickListener() { public void onClick(View v) {
            if (empty) designTheme(); else applyPremium(inUse ? null : id);
        }};
        btn.setOnClickListener(onTap);
        if (!inUse) cell.setOnClickListener(onTap);
        if (mine) more.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (empty) importTheme(); else designTheme();
        }});
        else more.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            new TB(act, Main.dlg()).raw()
                .setTitle(I18n.t(Prem.name(id)))
                .setMessage(I18n.t(Prem.desc(id)) + "\n\n" + I18n.t("Sigue el modo claro u oscuro de Apariencia."))
                .setPositiveButton(I18n.t("Cerrar"), null)
                .show();
        }});
        if (act.getPackageName().endsWith(".debug") && !free) {
            // solo en iGARAGE Prueba: probar el desbloqueo de verdad (con el ID y el código de esta pantalla)
            final boolean t = act.prefs.getBoolean("lic_test", false);
            TextView tt = act.tv(t ? "Prueba: volver a aplicar sin código" : "Prueba: desbloquear como en la versión normal", 11, Main.RED, true);
            Personalizacion.multiLine(tt);
            tt.setPadding((int) (2 * act.s), (int) (6 * act.s), 0, 0);
            cell.addView(tt);
            tt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                act.prefs.edit().putBoolean("lic_test", !t).apply();
                act.showSettings(Main.C_STYLE); }});
        }
        return cell;
    }

    void runDock(int i) {
        String t = act.barra.dockTarget(i);
        if (t.startsWith("app:")) {
            try {
                Intent it = new Intent(Intent.ACTION_MAIN);
                it.addCategory(Intent.CATEGORY_LAUNCHER);
                it.setComponent(ComponentName.unflattenFromString(t.substring(4)));
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                act.startActivity(it);
            } catch (Throwable e) {
                act.toast("No se pudo abrir «" + act.barra.dockName(i) + "». Déjalo presionado para elegir otra app.");
            }
            return;
        }
        runFn(t.substring(3));
    }

    void runFn(String id) {
        if ("radio".equals(id)) act.inicioPred.openSlot(0);
        else if ("bt".equals(id)) act.inicioPred.openSlot(1);
        else if ("cam".equals(id)) act.inicioPred.openSlot(2);
        else if ("files".equals(id)) act.inicioPred.openSlot(3);
        else if ("settings".equals(id)) act.inicioPred.openSlot(4);
        else if ("web".equals(id)) act.inicioPred.openBrowser();
        else if ("music".equals(id)) openMusicApp();
        else if ("nav".equals(id)) openNavApp();
        else if ("aa".equals(id)) act.inicioPred.openAndroidAuto();
        else if ("carplay".equals(id)) act.openCarPlay();
        else if ("nav_home".equals(id)) navigateSavedSlot("nav_home", "Casa");
        else if ("nav_work".equals(id)) navigateSavedSlot("nav_work", "Trabajo");
        else if ("obd".equals(id)) act.escaner.openVehiclePanel();
        else if ("phone".equals(id)) act.celular.openPhonePanel();
        else act.cajon.openDrawer();
    }

    void navigateSavedSlot(String key, String label) {
        Nav.Place p = Nav.savedPlace(act, key);
        if (p == null) {
            act.toast("Configura «" + label + "» primero en Navegación");
            if (act.prefs.getBoolean("map_live", true)) openNavSearch();
            return;
        }
        startInternalNav(p);
    }

    /** Menú del botón N: cambiar app o función, cambiar nombre, volver a lo de siempre. */
    void dockMenu(final int i, final Runnable after) {
        final String def = act.barra.dockFn(act.barra.dockDefault(i))[1];
        new TB(act, Main.dlg())
            .setTitle("Botón " + (i + 1) + " · " + act.barra.dockName(i))
            .setItems(new String[]{"Cambiar app o función", "Cambiar el nombre", "Restablecer (" + ("web".equals(act.barra.dockDefault(i)) ? "Navegador" : def) + ")"},
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) pickDock(i, after);
                        else if (w == 1) renameDock(i, after);
                        else {
                            act.prefs.edit().remove("dock_" + i).remove("dock_" + i + "_name").apply();
                            act.toast("Botón restablecido");
                            dockChanged(after);
                        }
                    }
                })
            .setNegativeButton("Cerrar", null)
            .show();
    }

    void dockChanged(Runnable after) {
        act.rebuild();
        if (after != null) after.run();
    }

    void pickDock(final int i, final Runnable after) {
        final Main.TargetCb save = new Main.TargetCb() { public void on(String target) {
            act.prefs.edit().putString("dock_" + i, target).remove("dock_" + i + "_name").apply();
            act.toast("Guardado: " + act.barra.dockName(i));
            dockChanged(after);
        }};
        final List<String[]> extra = new ArrayList<String[]>();
        extra.add(new String[]{"fns", "★  Funciones de iGARAGE (Música, Navegación, Android Auto…)", "apps"});
        pickApp("¿Qué abre el botón " + (i + 1) + "?", extra, null, true, new Main.TargetCb() { public void on(String target) {
            if (!"fns".equals(target)) { save.on(target); return; }
            List<String[]> fns = new ArrayList<String[]>();
            for (String[] f : Main.DOCK_FNS) fns.add(new String[]{"fn:" + f[0], f[1], f[2]});
            pickApp("Función del botón " + (i + 1), fns, null, false, save);
        }});
    }

    void renameDock(final int i, final Runnable after) {
        final android.widget.EditText et = act.mant.field();
        et.setSingleLine(true);
        et.setText(act.barra.dockName(i));
        et.setSelection(et.getText().length());
        FrameLayout wrap = new FrameLayout(act);
        int pad = (int) (20 * act.s);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et);
        new TB(act, Main.dlg())
            .setTitle("Nombre del botón " + (i + 1) + " (vacío = el de la app)")
            .setView(wrap)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                act.prefs.edit().putString("dock_" + i + "_name", et.getText().toString().trim()).apply();
                dockChanged(after);
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /**
     * Lista para elegir una app, con su ícono. `extra`: opciones fijas arriba ({valor, texto, ícono}).
     * `pin`: paquetes que van primero (p. ej. apps de navegación). Devuelve "app:paquete/Actividad" o el valor extra.
     */
    void pickApp(String title, final List<String[]> extra, String[] pin, boolean withApps, final Main.TargetCb cb) {
        final PackageManager pm = act.getPackageManager();
        final List<ResolveInfo> list = new ArrayList<ResolveInfo>();
        if (withApps) {
            if (pin != null) for (String p : pin) for (ResolveInfo r : act.apps) if (r.activityInfo.packageName.equals(p)) list.add(r);
            for (ResolveInfo r : act.apps) if (!list.contains(r)) list.add(r);
        }
        final int nx = extra == null ? 0 : extra.size();
        final HashMap<Integer, Drawable> icons = new HashMap<Integer, Drawable>();
        BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return nx + list.size(); }
            public Object getItem(int pos) { return pos; }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View cv, ViewGroup parent) {
                LinearLayout row = new LinearLayout(act);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding((int) (20 * act.s), (int) (10 * act.s), (int) (20 * act.s), (int) (10 * act.s));
                TextView t;
                if (pos < nx) {
                    String[] e = extra.get(pos);
                    View ic = e[2] != null ? act.icon(e[2], 28) : new View(act);
                    row.addView(ic, new LinearLayout.LayoutParams((int) (36 * act.s), (int) (28 * act.s)));
                    t = act.tv(e[1], 17, Main.LIGHT ? 0xFF1A1A1A : Color.WHITE, true);
                } else {
                    ResolveInfo r = list.get(pos - nx);
                    Drawable d = icons.get(pos);
                    if (d == null) { try { d = act.barra.iconOf(r); } catch (Throwable e) { d = null; } if (d != null) icons.put(pos, d); }
                    ImageView iv = new ImageView(act);
                    iv.setImageDrawable(d);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    row.addView(iv, new LinearLayout.LayoutParams((int) (36 * act.s), (int) (36 * act.s)));
                    t = act.tv(String.valueOf(r.loadLabel(pm)), 17, Main.LIGHT ? 0xFF1A1A1A : Color.WHITE, false);
                }
                t.setPadding((int) (16 * act.s), 0, 0, 0);
                row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                return row;
            }
        };
        new TB(act, Main.dlg())
            .setTitle(title)
            .setAdapter(ad, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    if (which < nx) { cb.on(extra.get(which)[0]); return; }
                    ResolveInfo r = list.get(which - nx);
                    cb.on("app:" + new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString());
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    String firstInstalled(String[] pkgs) {
        for (String p : pkgs) if (act.getPackageManager().getLaunchIntentForPackage(p) != null) return p;
        return null;
    }

    /** Android 5+: suena música pero iGARAGE no tiene «Acceso a notificaciones», así que no puede ver la canción. */
    boolean wantsNotifAccess() {
        if (Main.SDK < 21 || act.curTitle != null || act.curArtist != null || act.prefs.getBoolean("notif_hint_off", false)) return false;
        try {
            if (Modern.notificationAccess(act)) return false;
            return ((AudioManager) act.getSystemService(act.AUDIO_SERVICE)).isMusicActive();
        } catch (Throwable e) { return false; }
    }

    /** Explica el permiso y abre el ajuste; si la pantalla no lo tiene, da el comando de ADB. */
    void askNotifAccess() {
        new TB(act, Main.dlg())
            .setTitle("Ver la canción de tus apps")
            .setMessage("Para mostrar la canción, el artista y la carátula de Spotify, YouTube Music y otras apps, iGARAGE necesita «Acceso a notificaciones». Solo lo usa para leer lo que suena: no guarda ni envía nada.")
            .setPositiveButton("Activar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                try { act.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Throwable e) { notifAccessAdb(); }
            }})
            .setNeutralButton("No volver a mostrar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                act.prefs.edit().putBoolean("notif_hint_off", true).apply();
                act.exportarBt.renderTrack();
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Pantallas sin el ajuste de «Acceso a notificaciones»: se activa desde una computadora con ADB. */
    void notifAccessAdb() {
        String cn = act.getPackageName() + "/" + MediaListener.class.getName();
        String cmd = Main.SDK >= 27 ? "adb shell cmd notification allow_listener " + cn
            : "adb shell settings put secure enabled_notification_listeners " + cn;
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Ver la canción de tus apps"))
            .setMessage(I18n.t("Esta pantalla no tiene el ajuste de «Acceso a notificaciones». Se puede activar una sola vez desde una computadora con ADB:") + "\n\n" + cmd)
            .setPositiveButton("OK", null)
            .show();
    }

    void openMusicApp() {
        if (act.notifHint && wantsNotifAccess()) { askNotifAccess(); return; }
        if (act.launchSaved("music_app")) return;
        if ("Android Auto".equals(act.curSource) && act.launchPkg(Main.PKG_HUR)) return;
        if ("Bluetooth".equals(act.curSource)) { ComponentName cn = act.btMusicApp(); if (cn != null && act.launchComponent(cn)) return; }
        String p = firstInstalled(Main.MUSIC_PKGS);
        if (p != null && act.launchPkg(p)) return;
        act.toast("Elige tu app de música");
        act.inicioPred.pickFor("music_app", "Música", null);
    }

    /** App de navegación elegida; si se elige integrada en el mapa, abre búsqueda/menú interno. */
    void openNavApp() {
        String navPref = act.prefs.getString("nav_app", null);
        if (act.prefs.getBoolean("map_live", true) && "internal".equals(navPref)) {
            if (Nav.active != null) openNavMenu();
            else openNavSearch();
            return;
        }
        openExternalNavApp();
    }

    void openExternalNavApp() {
        String navPref = act.prefs.getString("nav_app", null);
        if (navPref != null && !"internal".equals(navPref) && act.launchSaved("nav_app")) return;
        String p = firstInstalled(Main.NAV_PKGS);
        if (p != null && act.launchPkg(p)) return;
        act.toast("Elige tu app de navegación");
        act.inicioPred.pickFor("nav_app", "Navegación", null);
    }

    void openNavSearch() {
        openNavSearch(false);
    }

    void openNavSearch(final boolean insertActive) {
        if (!act.prefs.getBoolean("map_live", true)) { act.toast("Activa el mapa en vivo en Ajustes → Mapa y clima"); return; }
        final android.app.AlertDialog[] dref = new android.app.AlertDialog[1];
        final boolean[] addStopMode = {false};
        LinearLayout wrap = new LinearLayout(act);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * act.s);
        wrap.setPadding(pad, pad / 2, pad, 0);

        final android.widget.EditText et = act.mant.field();
        et.setSingleLine(true);
        et.setHint(I18n.t(insertActive ? "Buscar parada intermedia" : "Escribe una dirección o lugar"));
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                    searchNav(et.getText().toString(), insertActive, addStopMode[0]);
                    return true;
                }
                return false;
            }
        });
        wrap.addView(et, new LinearLayout.LayoutParams(-1, -2));

        android.widget.ScrollView sc = new android.widget.ScrollView(act);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, (int) (10 * act.s), 0, 0);

        if (!insertActive && !act.pendingStops.isEmpty()) {
            LinearLayout hdrRow = new LinearLayout(act);
            hdrRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView stHdr = act.tv(I18n.t("PARADAS") + " (" + act.pendingStops.size() + ")", 11, Main.RED, true);
            hdrRow.addView(stHdr, new LinearLayout.LayoutParams(0, -2, 1));
            TextView clrBtn = act.tv("Limpiar", 11, Main.MUTED, true);
            clrBtn.setPadding((int) (8 * act.s), (int) (4 * act.s), (int) (4 * act.s), (int) (4 * act.s));
            clrBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    act.pendingStops.clear();
                    if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                    openNavSearch(false);
                }
            });
            hdrRow.addView(clrBtn);
            body.addView(hdrRow);
            for (int i = 0; i < act.pendingStops.size(); i++) {
                final int stopIdx = i;
                Nav.Place st = act.pendingStops.get(i);
                LinearLayout sRow = new LinearLayout(act);
                sRow.setGravity(Gravity.CENTER_VERTICAL);
                sRow.setBackground(act.round(Main.INNER, 10));
                sRow.setPadding((int) (12 * act.s), (int) (8 * act.s), (int) (12 * act.s), (int) (8 * act.s));
                TextView sTv = act.tv("", 13, Main.TEXT, true);
                sTv.setText((i + 1) + ". " + st.name);
                sRow.addView(sTv, new LinearLayout.LayoutParams(0, -2, 1));
                TextView del = act.tv("✕", 13, Main.MUTED, true);
                del.setPadding((int) (10 * act.s), (int) (2 * act.s), (int) (2 * act.s), (int) (2 * act.s));
                del.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (stopIdx < act.pendingStops.size()) act.pendingStops.remove(stopIdx);
                        if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                        openNavSearch(false);
                    }
                });
                sRow.addView(del);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
                slp.topMargin = (int) (4 * act.s);
                slp.bottomMargin = (int) (4 * act.s);
                body.addView(sRow, slp);
            }
        }

        if (!insertActive) {
            final TextView addStopPill = act.tv("+ Añadir parada intermedia", 12, Main.SOFT, true);
            addStopPill.setGravity(Gravity.CENTER);
            addStopPill.setBackground(act.round(Main.INNER, 10));
            addStopPill.setPadding((int) (12 * act.s), (int) (7 * act.s), (int) (12 * act.s), (int) (7 * act.s));
            addStopPill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    addStopMode[0] = !addStopMode[0];
                    addStopPill.setBackground(act.round(addStopMode[0] ? Main.RED : Main.INNER, 10));
                    addStopPill.setTextColor(addStopMode[0] ? Color.WHITE : Main.SOFT);
                    addStopPill.setText(I18n.t(addStopMode[0] ? "Modo parada activo: elige una parada" : "+ Añadir parada intermedia"));
                }
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
            alp.bottomMargin = (int) (8 * act.s);
            body.addView(addStopPill, alp);
        }

        LinearLayout quickRow = new LinearLayout(act);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        addQuickSlot(quickRow, "nav_home", "Casa", true, dref, insertActive, addStopMode);
        addQuickSlot(quickRow, "nav_work", "Trabajo", false, dref, insertActive, addStopMode);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, -2);
        qlp.bottomMargin = (int) (8 * act.s);
        body.addView(quickRow, qlp);

        if (LiveMapView.fileMap != null) {
            LinearLayout catRow = new LinearLayout(act);
            catRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] cats = {
                {"fuel", "Gasolina"},
                {"health", "Salud"},
                {"parking", "Parqueo"},
                {"food", "Comida"}
            };
            for (int i = 0; i < cats.length; i++) {
                final String cKey = cats[i][0];
                final String cLbl = cats[i][1];
                TextView pill = act.tv(cLbl, 12, Main.TEXT, true);
                pill.setGravity(Gravity.CENTER);
                pill.setBackground(act.round(Main.INNER, 10));
                pill.setPadding((int) (6 * act.s), (int) (8 * act.s), (int) (6 * act.s), (int) (8 * act.s));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, -2, 1);
                if (i + 1 < cats.length) plp.rightMargin = (int) (6 * act.s);
                catRow.addView(pill, plp);
                pill.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                        searchNavCategory(cKey, cLbl, insertActive, addStopMode[0]);
                    }
                });
            }
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.bottomMargin = (int) (6 * act.s);
            body.addView(catRow, clp);
        }

        addPlaceSection(body, "FAVORITOS", Nav.favorites(act), dref, insertActive, addStopMode);
        addPlaceSection(body, "RECIENTES", Nav.recents(act), dref, insertActive, addStopMode);

        sc.addView(body, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(sc, new LinearLayout.LayoutParams(-1, -2));

        TB b = new TB(act, Main.dlg()).wide()
            .setTitle(insertActive ? "Añadir parada en ruta" : (!act.pendingStops.isEmpty() ? "Elegir destino final" : "¿A dónde vamos?"))
            .setView(wrap)
            .setPositiveButton("Buscar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { searchNav(et.getText().toString(), insertActive, addStopMode[0]); }
            })
            .setNegativeButton("Cancelar", null);
        if (!insertActive && Nav.active != null) {
            b.setNeutralButton("Detener", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { stopInternalNav(); }
            });
        }
        dref[0] = b.show();
    }

    void addQuickSlot(LinearLayout parent, final String key, final String label, boolean leftMarginRight,
                              final android.app.AlertDialog[] dref, final boolean insertActive, final boolean[] addStopMode) {
        final Nav.Place saved = Nav.savedPlace(act, key);
        LinearLayout slot = new LinearLayout(act);
        slot.setOrientation(LinearLayout.VERTICAL);
        slot.setBackground(act.round(Main.INNER, 12));
        slot.setPadding((int) (12 * act.s), (int) (9 * act.s), (int) (12 * act.s), (int) (9 * act.s));
        slot.addView(act.tv(label, 14, Main.TEXT, true));
        TextView sub = act.tv("", 11, saved != null ? Main.SOFT : Main.MUTED, false);
        sub.setText(saved != null ? saved.name : I18n.t("Toca para guardar GPS"));
        sub.setPadding(0, (int) (2 * act.s), 0, 0);
        slot.addView(sub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (leftMarginRight) lp.rightMargin = (int) (8 * act.s);
        parent.addView(slot, lp);
        slot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                if (saved != null) {
                    handlePickedPlace(saved, insertActive, addStopMode != null && addStopMode[0]);
                } else if (saveCurrentGpsAs(key, label)) {
                    openNavSearch(insertActive);
                }
            }
        });
        if (saved != null) {
            slot.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                    String[] items = {
                        I18n.t("Ir ahora"),
                        I18n.t("Añadir como parada"),
                        I18n.t("Actualizar con GPS actual"),
                        I18n.t("Borrar")
                    };
                    new TB(act, Main.dlg()).raw()
                        .setTitle(I18n.t(label))
                        .setItems(items, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) startInternalNav(saved);
                                else if (w == 1) handlePickedPlace(saved, insertActive, true);
                                else if (w == 2) { if (saveCurrentGpsAs(key, label)) openNavSearch(insertActive); }
                                else {
                                    Nav.setSavedPlace(act, key, null);
                                    act.toast("Eliminado");
                                    openNavSearch(insertActive);
                                }
                            }
                        })
                        .setNegativeButton(I18n.t("Cancelar"), null)
                        .show();
                    return true;
                }
            });
        }
    }

    boolean saveCurrentGpsAs(String key, String label) {
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) act.tarjetas.seedLastLocation();
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) {
            act.toast("Esperando señal GPS para guardar ubicación");
            return false;
        }
        Nav.Place p = new Nav.Place();
        p.name = I18n.t(label);
        p.sub = String.format(java.util.Locale.US, "%.5f, %.5f", act.wLat, act.wLon);
        p.lat = act.wLat;
        p.lon = act.wLon;
        Nav.setSavedPlace(act, key, p);
        act.toast("nav_home".equals(key) ? "Guardado en Casa" : "Guardado en Trabajo");
        return true;
    }

    void addPlaceSection(LinearLayout body, String title, List<Nav.Place> items,
                                 final android.app.AlertDialog[] dref, final boolean insertActive, final boolean[] addStopMode) {
        if (items == null || items.isEmpty()) return;
        TextView hdr = act.tv(title, 11, Main.MUTED, true);
        hdr.setPadding(0, (int) (8 * act.s), 0, (int) (6 * act.s));
        body.addView(hdr);
        for (int i = 0; i < items.size(); i++) {
            final Nav.Place p = items.get(i);
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(act.round(Main.INNER, 12));
            row.setPadding((int) (14 * act.s), (int) (10 * act.s), (int) (14 * act.s), (int) (10 * act.s));
            TextView nt = act.tv("", 15, Main.TEXT, true);
            nt.setText(p.name);
            row.addView(nt);
            if (p.sub != null && p.sub.length() > 0) {
                TextView st = act.tv("", 12, Main.MUTED, false);
                st.setText(p.sub);
                st.setPadding(0, (int) (2 * act.s), 0, 0);
                row.addView(st);
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = (int) (6 * act.s);
            body.addView(row, rlp);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                    handlePickedPlace(p, insertActive, addStopMode != null && addStopMode[0]);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                    openPlaceOptions(p);
                    return true;
                }
            });
        }
    }

    void openPlaceOptions(final Nav.Place p) {
        final boolean fav = Nav.isFavorite(act, p);
        String[] items = {
            I18n.t("Ir ahora"),
            I18n.t("Añadir como parada"),
            I18n.t(fav ? "Quitar de favoritos" : "Añadir a favoritos"),
            I18n.t("Guardar como Casa"),
            I18n.t("Guardar como Trabajo")
        };
        new TB(act, Main.dlg()).raw()
            .setTitle(p.name)
            .setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (w == 0) startInternalNav(p);
                    else if (w == 1) handlePickedPlace(p, false, true);
                    else if (w == 2) {
                        boolean added = Nav.toggleFavorite(act, p);
                        act.toast(added ? "Añadido a favoritos" : "Quitado de favoritos");
                    } else if (w == 3) {
                        Nav.setSavedPlace(act, "nav_home", p);
                        act.toast("Guardado en Casa");
                    } else {
                        Nav.setSavedPlace(act, "nav_work", p);
                        act.toast("Guardado en Trabajo");
                    }
                }
            })
            .setNegativeButton(I18n.t("Cerrar"), null)
            .show();
    }

    void handlePickedPlace(Nav.Place p, boolean insertActive, boolean asStop) {
        if (p == null) return;
        if (insertActive) {
            insertStopIntoActive(p);
            return;
        }
        if (asStop) {
            act.pendingStops.add(p);
            act.toast(I18n.t("Parada añadida") + ": " + p.name);
            openNavSearch(false);
            return;
        }
        startInternalNav(p);
    }

    void insertStopIntoActive(Nav.Place stop) { insertStopIntoActive(stop, null); }

    void insertStopIntoActive(Nav.Place stop, Voz.Done done) {
        Nav.Route cur = Nav.active;
        if (cur == null) {
            if (done == null) { startInternalNav(stop); return; }
            List<Nav.Place> one = new ArrayList<Nav.Place>(1);
            one.add(stop);
            startRouteWithStops(one, stop, false, done);
            return;
        }
        List<Nav.Place> stops = new ArrayList<Nav.Place>();
        if (cur.waypoints != null) stops.addAll(cur.waypoints);
        stops.add(stop);
        Nav.Place dest = new Nav.Place();
        dest.name = cur.destName != null && cur.destName.length() > 0
                ? cur.destName : String.format(java.util.Locale.US, "%.5f, %.5f", cur.destLat, cur.destLon);
        dest.lat = cur.destLat;
        dest.lon = cur.destLon;
        stops.add(dest);
        startRouteWithStops(stops, dest, false, done == null ? null : new Voz.Done() { public void done(String out) {
            done.done(out.startsWith("true") ? out.replaceFirst("^true: route to", "true: stop added; route to") : out);
        }});
    }

    // ── Voz: lugares cerca de ti, de tu destino o de un resultado anterior ──
    /** Resultados de la última búsqueda por voz, en el orden en que se leyeron (1 = el primero). */
    final List<Nav.Place> voicePlaces = new ArrayList<Nav.Place>();
    android.app.Dialog voicePlacesDlg;

    void voiceSearchPlaces(final String query, String near, int number, final Voz.Done done) {
        final String q = query == null ? "" : query.trim();
        if (q.length() == 0) { done.done("error: empty query"); return; }
        double lat, lon;
        final String ref;
        if ("destination".equals(near)) {
            Nav.Route r = Nav.active;
            if (r == null) { done.done("error: there is no active route, so there is no destination to search near"); return; }
            lat = r.destLat; lon = r.destLon;
            ref = "the destination" + (r.destName != null && r.destName.length() > 0 ? " (" + r.destName + ")" : "");
        } else if ("result".equals(near)) {
            if (number < 1 || number > voicePlaces.size())
                { done.done("error: there is no result number " + number + " from the last search"); return; }
            Nav.Place p = voicePlaces.get(number - 1);
            lat = p.lat; lon = p.lon;
            ref = "result " + number + " (" + p.name + ")";
        } else {
            if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) act.tarjetas.seedLastLocation();
            if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) { done.done("error: no GPS position yet"); return; }
            lat = act.wLat; lon = act.wLon;
            ref = "the car";
        }
        act.toast(I18n.t("Buscando") + ": " + q);
        Nav.searchNearby(act, q, lat, lon, act.tarjetas.useMph(), new Nav.SearchCb() {
            public void onResult(List<Nav.Place> places, String error) {
                if (act.isFinishing()) return;
                if (places == null) { done.done("error: search failed (" + error + ")"); return; }
                if (places.isEmpty()) { act.toast("No se encontraron resultados"); done.done("error: nothing found for \"" + q + "\" near " + ref); return; }
                voicePlaces.clear();
                voicePlaces.addAll(places);
                showVoicePlaces(q);
                StringBuilder sb = new StringBuilder("true: found " + places.size() + " near " + ref
                    + ", nearest first (shown numbered on the screen):");
                for (int i = 0; i < places.size(); i++) {
                    Nav.Place p = places.get(i);
                    sb.append(' ').append(i + 1).append(". ").append(p.name).append(" (").append(placeLine(p)).append(')');
                    sb.append(';');
                }
                sb.append(" No ratings or opening hours are available. Ask which one; then call self.navigation.choose_place.");
                done.done(sb.toString());
            }
        });
    }

    /** La lista en pantalla: tocar uno hace lo mismo que elegirlo por voz (parada si hay ruta, destino si no). */
    private void showVoicePlaces(String q) {
        if (voicePlacesDlg != null && voicePlacesDlg.isShowing()) voicePlacesDlg.dismiss();
        final List<Nav.Place> list = new ArrayList<Nav.Place>(voicePlaces);
        String[] rows = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Nav.Place p = list.get(i);
            String line = placeLine(p);
            rows[i] = (i + 1) + ".  " + p.name + (line.length() > 0 ? "\n      " + line : "");
        }
        voicePlacesDlg = new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Resultados") + ": " + q)
            .setItems(rows, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (Nav.active != null) insertStopIntoActive(list.get(w)); else startInternalNav(list.get(w));
                }
            })
            .setNegativeButton(I18n.t("Cerrar"), null)
            .show();
    }

    /** Dirección corta y distancia, para leer y para la lista. */
    private static String placeLine(Nav.Place p) {
        String s = p.sub != null ? p.sub : "";
        if (p.near != null) s = s.length() > 0 ? s + " · " + p.near : p.near;
        return s;
    }

    void voiceChoosePlace(int number, String mode, Voz.Done done) {
        if (voicePlaces.isEmpty()) { done.done("error: there are no search results; call self.navigation.search_places first"); return; }
        if (number < 1 || number > voicePlaces.size()) { done.done("error: choose a number from 1 to " + voicePlaces.size()); return; }
        if (voicePlacesDlg != null && voicePlacesDlg.isShowing()) voicePlacesDlg.dismiss();
        Nav.Place p = voicePlaces.get(number - 1);
        if ("stop".equals(mode) && Nav.active != null) { insertStopIntoActive(p, done); return; }
        List<Nav.Place> one = new ArrayList<Nav.Place>(1);
        one.add(p);
        act.pendingStops.clear();
        startRouteWithStops(one, p, false, done);
    }

    void searchNav(String query, final boolean insertActive, final boolean asStop) {
        final String q = query == null ? "" : query.trim();
        if (q.length() == 0) { act.toast("Escribe una dirección o lugar"); return; }
        act.toast("Buscando…");
        Nav.search(act, q, act.wLat, act.wLon, act.tarjetas.useMph(), new Nav.SearchCb() {
            public void onResult(List<Nav.Place> places, String error) {
                if (act.isFinishing()) return;
                if (places == null) { act.toast(error != null ? error : "No se pudo buscar"); return; }
                if (places.isEmpty()) { act.toast("No se encontraron resultados"); return; }
                String pfx = I18n.t(insertActive || asStop ? "Elegir parada" : "Resultados");
                showSearchResults(pfx + ": " + q, places, insertActive, asStop);
            }
        });
    }

    /** Voz: busca el destino y arranca la ruta en el mapa de iGARAGE con el primer resultado, sin preguntar. */
    void voiceNav(String query, final Voz.Done done) {
        final String q = query == null ? "" : query.trim();
        if (q.length() == 0) { if (done != null) done.done("error: empty destination"); return; }
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) act.tarjetas.seedLastLocation();
        act.toast("Buscando…");
        Nav.search(act, q, act.wLat, act.wLon, act.tarjetas.useMph(), new Nav.SearchCb() {
            public void onResult(List<Nav.Place> places, String error) {
                if (act.isFinishing()) return;
                if (places == null) {
                    act.toast(error != null ? error : "No se pudo buscar");
                    if (done != null) done.done("error: the place search failed (" + (error != null ? error : "no connection") + ")");
                    return;
                }
                if (places.isEmpty()) {
                    act.toast("No se encontraron resultados");
                    if (done != null) done.done("error: no place found for \"" + q + "\"");
                    return;
                }
                // por voz no hay lista para elegir: el resultado más cercano al carro (evita un homónimo en otro país)
                Nav.Place dest = places.get(0);
                if (!Double.isNaN(act.wLat) && !Double.isNaN(act.wLon)) {
                    double best = Double.MAX_VALUE;
                    for (Nav.Place p : places) {
                        double d = Nav.approxDist(act.wLat, act.wLon, p.lat, p.lon);
                        if (d < best) { best = d; dest = p; }
                    }
                }
                List<Nav.Place> stops = new ArrayList<Nav.Place>(1);
                stops.add(dest);
                act.pendingStops.clear();
                startRouteWithStops(stops, dest, false, done);   // sin elegir entre rutas: va directo a la primera
            }
        });
    }

    void searchNavCategory(String cat, final String label, final boolean insertActive, final boolean asStop) {
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) act.tarjetas.seedLastLocation();
        act.toast("Buscando…");
        Nav.searchCategory(cat, act.wLat, act.wLon, act.tarjetas.useMph(), new Nav.SearchCb() {
            public void onResult(List<Nav.Place> places, String error) {
                if (act.isFinishing()) return;
                if (places == null || places.isEmpty()) {
                    act.toast(error != null ? error : "No se encontraron resultados");
                    return;
                }
                String tit = insertActive || asStop ? I18n.t("Elegir parada") + " · " + I18n.t(label) : I18n.t(label);
                showSearchResults(tit, places, insertActive, asStop);
            }
        });
    }

    void showSearchResults(String title, final List<Nav.Place> places, final boolean insertActive, final boolean asStop) {
        BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return places.size(); }
            public Object getItem(int pos) { return places.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View cv, ViewGroup parent) {
                Nav.Place p = places.get(pos);
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding((int) (22 * act.s), (int) (12 * act.s), (int) (22 * act.s), (int) (12 * act.s));
                TextView t = act.tv("", 16, Main.TEXT, true);
                t.setText(p.name);
                row.addView(t);
                if (p.sub != null && p.sub.length() > 0) {
                    TextView sub = act.tv("", 13, Main.MUTED, false);
                    sub.setText(p.sub);
                    sub.setPadding(0, (int) (2 * act.s), 0, 0);
                    row.addView(sub);
                }
                return row;
            }
        };
        new TB(act, Main.dlg()).raw()
            .setTitle(title)
            .setAdapter(ad, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { handlePickedPlace(places.get(w), insertActive, asStop); }
            })
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    void startInternalNav(final Nav.Place dest) {
        List<Nav.Place> stops = new ArrayList<Nav.Place>(act.pendingStops.size() + 1);
        stops.addAll(act.pendingStops);
        stops.add(dest);
        boolean wantAlt = stops.size() == 1 && act.prefs.getBoolean("nav_alternatives", true);
        startRouteWithStops(stops, dest, wantAlt);
    }

    void startRouteWithStops(final List<Nav.Place> stops, final Nav.Place dest, boolean wantAlt) {
        startRouteWithStops(stops, dest, wantAlt, null);
    }

    /** done (puede ser null): avisa al asistente de voz con la ruta ya en el mapa o con el motivo del fallo. */
    void startRouteWithStops(final List<Nav.Place> stops, final Nav.Place dest, boolean wantAlt, final Voz.Done done) {
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) act.tarjetas.seedLastLocation();
        if (Double.isNaN(act.wLat) || Double.isNaN(act.wLon)) {
            act.toast("Esperando señal GPS para calcular la ruta");
            if (done != null) done.done("error: no GPS position yet, cannot calculate the route");
            return;
        }
        Nav.saveRecent(act, dest);
        if (Nav.active == null) Nav.savedHeadingUp = act.prefs.getBoolean("map_heading", false);
        act.toast("Calculando ruta…");
        Nav.fetchRoutes(act, act.wLat, act.wLon, stops, wantAlt && stops.size() == 1, new Nav.RoutesCb() {
            public void onRoutes(List<Nav.Route> routes, String error) {
                if (act.isFinishing()) return;
                if (routes == null || routes.isEmpty()) {
                    android.util.Log.w("GarageNav", "sin ruta: " + error);
                    act.toast(error != null ? error : "No se pudo calcular la ruta");
                    if (done != null) done.done("error: could not calculate the route (" + (error != null ? error : "unknown") + ")");
                    return;
                }
                act.pendingStops.clear();
                act.cockpitUi.cockpitShowMap();   // Sport Cockpit: la píldora pasa sola a la vista Mapa
                if (routes.size() == 1) activateChosenRoute(routes.get(0));
                else showRouteChooser(routes);
                if (done != null) {
                    Nav.Route r0 = routes.get(0);
                    done.done(String.format(java.util.Locale.US,
                        "true: route to %s is on the iGARAGE map with turn-by-turn directions, %d min, %.1f km",
                        dest.name, Math.round(r0.totalDurS / 60.0), r0.totalDistM / 1000.0));
                }
            }
        });
    }

    void activateChosenRoute(final Nav.Route r) {
        Nav.activate(act, r);
        Nav.announceStart(act, r);
        LiveMapView.headingUp = true;
        act.tarjetas.updateNavHud();
        // si se estaba explorando el mapa o tenía zoom a mano (p. ej. alejado para el toque largo), la guía arranca
        // mirando al carro con el zoom según la velocidad: primero se ve la ruta un momento y luego vuelve a «Seguir»,
        // deslizándose (si la ruta sigue activa)
        if (act.liveMap != null) {
            act.liveMap.invalidate();
            if (!act.liveMap.isFollowing()) {
                final LiveMapView lmv = act.liveMap;
                lmv.holdLow(true);   // con «Abajo», el carro baja recién cuando la vista vuelve a él
                act.h.postDelayed(new Runnable() { public void run() {
                    if (act.liveMap == lmv && Nav.active == r) lmv.backToCar();
                    else lmv.holdLow(false);
                }}, 700);
            } else act.liveMap.holdLow(false);
        }
        if (!r.incidents.isEmpty()) {
            act.toast(r.incidents.size() + " " + I18n.t(r.incidents.size() == 1 ? "incidente en la ruta" : "incidentes en la ruta"));
        } else if ("cache".equals(r.source)) {
            act.toast("Ruta guardada (sin conexión)");
        } else if (r.offline) {
            act.toast("Ruta aproximada (mapa local sin conexión)");
        }
    }

    void showRouteChooser(final List<Nav.Route> routes) {
        final Nav.Route prevActive = Nav.active;
        Nav.active = routes.get(0);
        Nav.altRoutes = new ArrayList<Nav.Route>(routes.subList(1, routes.size()));
        if (act.liveMap != null) act.liveMap.invalidate();

        final boolean mph = act.tarjetas.useMph();
        BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return routes.size(); }
            public Object getItem(int pos) { return routes.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View cv, ViewGroup parent) {
                Nav.Route rt = routes.get(pos);
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding((int) (22 * act.s), (int) (12 * act.s), (int) (22 * act.s), (int) (12 * act.s));
                TextView t = act.tv("", 16, pos == 0 ? Main.RED : Main.TEXT, true);
                t.setText(I18n.t("Ruta") + " " + (pos + 1) + (pos == 0 ? " · " + I18n.t("Más rápida") : ""));
                row.addView(t);
                String detail = Nav.fmtEta(act, rt.totalDurS, rt.totalDistM, mph);
                int dMin = (int) Math.round(rt.trafficDelayS / 60.0);
                if (dMin >= 1) detail += " (+" + dMin + " min)";
                if (!rt.incidents.isEmpty()) {
                    detail += " · " + rt.incidents.size() + " " + I18n.t(rt.incidents.size() == 1 ? "incidente" : "incidentes");
                }
                TextView sub = act.tv("", 13, Main.MUTED, false);
                sub.setText(detail);
                sub.setPadding(0, (int) (2 * act.s), 0, 0);
                row.addView(sub);
                return row;
            }
        };
        final boolean[] chosen = {false};
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Elegir ruta"))
            .setAdapter(ad, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    chosen[0] = true;
                    activateChosenRoute(routes.get(w));
                }
            })
            .setNegativeButton(I18n.t("Cancelar"), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (!chosen[0]) {
                        Nav.active = prevActive;
                        Nav.altRoutes = null;
                        act.tarjetas.updateNavHud();
                        if (act.liveMap != null) act.liveMap.invalidate();
                    }
                }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) {
                    if (!chosen[0]) {
                        Nav.active = prevActive;
                        Nav.altRoutes = null;
                        act.tarjetas.updateNavHud();
                        if (act.liveMap != null) act.liveMap.invalidate();
                    }
                }
            })
            .show();
    }

    void showIncidentsDialog(Nav.Route r) {
        if (r == null || r.incidents.isEmpty()) return;
        LinearLayout lay = new LinearLayout(act);
        lay.setOrientation(LinearLayout.VERTICAL);
        lay.setPadding((int) (20 * act.s), (int) (8 * act.s), (int) (20 * act.s), (int) (8 * act.s));
        for (int i = 0; i < r.incidents.size(); i++) {
            Nav.Incident inc = r.incidents.get(i);
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(act.round(Main.INNER, 10));
            row.setPadding((int) (12 * act.s), (int) (9 * act.s), (int) (12 * act.s), (int) (9 * act.s));
            TextView t = act.tv("", 14, Main.TEXT, true);
            t.setSingleLine(false);
            t.setText(inc.desc != null && inc.desc.length() > 0 ? inc.desc : Nav.incidentLabel(inc.category));
            row.addView(t);
            if (inc.delayS >= 60) {
                TextView sub = act.tv("", 12, 0xFFF5A623, false);
                sub.setText("+" + Math.round(inc.delayS / 60.0) + " min");
                sub.setPadding(0, (int) (2 * act.s), 0, 0);
                row.addView(sub);
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = (int) (6 * act.s);
            lay.addView(row, rlp);
        }
        android.widget.ScrollView sc = new android.widget.ScrollView(act);
        sc.addView(lay);
        new TB(act, Main.dlg()).wide()
            .setTitle("Incidentes en la ruta")
            .setView(sc)
            .setPositiveButton("Cerrar", null)
            .show();
    }

    void stopInternalNav() {
        Nav.stop(act);
        LiveMapView.headingUp = act.prefs.getBoolean("map_heading", false);
        act.tarjetas.updateNavHud();
        if (act.liveMap != null) act.liveMap.invalidate();
    }

    void openNavMenu() {
        final Nav.Route r = Nav.active;
        if (r == null) { openNavSearch(); return; }
        final boolean voice = act.prefs.getBoolean("nav_voice", true);
        final boolean clockEta = act.prefs.getBoolean("nav_eta_clock", false);
        final boolean heading = LiveMapView.headingUp;
        final Nav.Place curDest = new Nav.Place();
        curDest.name = r.destName != null && r.destName.length() > 0
                ? r.destName : String.format(java.util.Locale.US, "%.5f, %.5f", r.destLat, r.destLon);
        curDest.lat = r.destLat;
        curDest.lon = r.destLon;
        final boolean favNow = Nav.isFavorite(act, curDest);

        final java.util.List<String> labels = new java.util.ArrayList<String>();
        final java.util.List<Runnable> actions = new java.util.ArrayList<Runnable>();
        if (!r.incidents.isEmpty()) {
            labels.add(I18n.t("Incidentes en la ruta") + " (" + r.incidents.size() + ")");
            actions.add(new Runnable() { public void run() { showIncidentsDialog(r); } });
        }
        labels.add(I18n.t("Cambiar destino"));
        actions.add(new Runnable() { public void run() { openNavSearch(false); } });
        labels.add(I18n.t("Añadir parada en ruta"));
        actions.add(new Runnable() { public void run() { openNavSearch(true); } });
        labels.add(I18n.t(clockEta ? "Mostrar tiempo restante" : "Mostrar hora de llegada"));
        actions.add(new Runnable() {
            public void run() {
                act.prefs.edit().putBoolean("nav_eta_clock", !clockEta).apply();
                act.tarjetas.updateNavHud();
            }
        });
        labels.add(I18n.t(voice ? "Silenciar voz de guía" : "Activar voz de guía"));
        actions.add(new Runnable() {
            public void run() {
                act.prefs.edit().putBoolean("nav_voice", !voice).apply();
                act.toast(!voice ? "Voz activada" : "Voz silenciada");
            }
        });
        labels.add(I18n.t(heading ? "Vista Norte arriba" : "Vista en dirección de marcha"));
        actions.add(new Runnable() {
            public void run() {
                LiveMapView.headingUp = !heading;
                if (act.liveMap != null) act.liveMap.invalidate();
            }
        });
        labels.add(I18n.t("Recalcular ruta"));
        actions.add(new Runnable() {
            public void run() {
                List<Nav.Place> stops = new ArrayList<Nav.Place>();
                if (r.waypoints != null) stops.addAll(r.waypoints);
                stops.add(curDest);
                startRouteWithStops(stops, curDest, false);
            }
        });
        labels.add(I18n.t(favNow ? "Quitar de favoritos" : "Añadir a favoritos"));
        actions.add(new Runnable() {
            public void run() {
                boolean added = Nav.toggleFavorite(act, curDest);
                act.toast(added ? "Añadido a favoritos" : "Quitado de favoritos");
            }
        });
        labels.add(I18n.t("Guardar como Casa"));
        actions.add(new Runnable() {
            public void run() {
                Nav.setSavedPlace(act, "nav_home", curDest);
                act.toast("Guardado en Casa");
            }
        });
        labels.add(I18n.t("Guardar como Trabajo"));
        actions.add(new Runnable() {
            public void run() {
                Nav.setSavedPlace(act, "nav_work", curDest);
                act.toast("Guardado en Trabajo");
            }
        });
        labels.add(I18n.t("Abrir en otra app"));
        actions.add(new Runnable() { public void run() { openExternalNavApp(); } });
        labels.add(I18n.t("Detener navegación"));
        actions.add(new Runnable() { public void run() { stopInternalNav(); } });

        String title = r.destName != null && r.destName.length() > 0 ? r.destName : I18n.t("Navegación en el mapa");
        if ("cache".equals(r.source)) title = title + " (" + I18n.t("ruta guardada") + ")";
        else if (r.offline) title = title + " (" + I18n.t("sin conexión · aproximada") + ")";
        else if ("tomtom".equals(r.source)) title = title + " (" + I18n.t("con tráfico") + ")";
        new TB(act, Main.dlg()).raw()
            .setTitle(title)
            .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (w >= 0 && w < actions.size()) actions.get(w).run();
                }
            })
            .setNegativeButton(I18n.t("Cerrar"), null)
            .show();
    }

    String autoLabel(String key, String[] pkgs, String none) {
        String c = act.prefs.getString(key, null);
        if ("nav_app".equals(key) && "internal".equals(c)) {
            return I18n.t("En el mapa de iGARAGE");
        }
        if (c != null) return act.labelOf(c);
        String p = firstInstalled(pkgs);
        return p != null ? "Automático · " + act.labelOf(p) : none;
    }
}
