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
final class Aceite {
    final Main act;

    Aceite(Main act) { this.act = act; }

    long odoSavedAt;

    float odoKm() { return act.prefs.getFloat("odo_base_km", 0) + act.prefs.getFloat("odo_gps_m", 0) / 1000f; }
    boolean oilOn() { return act.prefs.getBoolean("oil_on", false); }
    float oilNextKm() { return act.prefs.getFloat("oil_last_km", 0) + act.prefs.getFloat("oil_interval_km", 5000); }
    // Unidad de los mantenimientos (aceite, tareas, kilometraje del tablero). Todo se guarda en km; esto es lo que se
    // muestra y se pide. #87 (RGalindo2004): puede ser distinta de la de la velocidad (carro importado que marca millas).
    float toUnit(float km) { return maintMiles() ? km * 0.621371f : km; }
    float fromUnit(float v) { return maintMiles() ? v / 0.621371f : v; }
    String unit() { return maintMiles() ? "mi" : "km"; }

    /** Millas en los mantenimientos: lo elegido en Tu vehículo → Unidades → Mantenimientos, o lo mismo que la velocidad. */
    boolean maintMiles() {
        String u = act.prefs.getString("maint_unit", "same");
        if ("mi".equals(u)) return true;
        if ("km".equals(u)) return false;
        return act.tarjetas.useMph();
    }
    String fmtDist(float km) {
        return I18n.integer(Math.round(toUnit(km))) + " " + unit();
    }

    void odoStep(Location l) {
        if (!TarjetasInicio.validLoc(l)) return;
        if (!act.mant.odoNeeded()) return;
        // con el escáner OBD entregando la velocidad, la distancia la pone el escáner (#52): el GPS no suma, pero
        // sigue la posición para no sumar de golpe el tramo recorrido cuando el escáner se desconecte
        if (obdDistOn()) { act.odoLast = l; return; }
        if (l.hasAccuracy() && l.getAccuracy() > 40) return;
        if (act.odoLast == null) { act.odoLast = l; return; }
        float d = act.odoLast.distanceTo(l);
        float dt = Math.max(1, (l.getTime() - act.odoLast.getTime()) / 1000f);
        if (d < 20) return;                                 // ruido del GPS con el carro quieto
        if (d / dt > 70) { act.odoLast = l; return; }           // salto imposible (> 250 km/h): se descarta
        act.odoLast = l;
        odoAdd(d);
    }

    /** Suma metros al kilometraje estimado; se guarda cada 200 m o cada minuto. */
    void odoAdd(float d) {
        act.odoPending += d;
        long now = SystemClock.elapsedRealtime();
        if (act.odoPending >= 200 || now - odoSavedAt > 60000) {
            act.prefs.edit().putFloat("odo_gps_m", act.prefs.getFloat("odo_gps_m", 0) + act.odoPending).apply();
            act.odoPending = 0;
            odoSavedAt = now;
            updateOilBadge();
        }
    }

    /** El auto simulado no cuenta para el kilometraje ni la velocidad (salvo el ajuste de prueba). */
    boolean obdDemoAddr() {
        return "demo".equals(act.prefs.getString("obd_addr", "demo")) && !act.obdSpeedDemo
            && !(act.getPackageName().endsWith(".debug") && act.prefs.getBoolean("obd_speed_demo", false));
    }

    /** El escáner está entregando la velocidad ahora (lectura de hace menos de 3 s). */
    boolean obdDistOn() {
        return act.escaner.obdOn() && Obd.status == Obd.LIVE && Obd.SPEED.has()
            && SystemClock.elapsedRealtime() - Obd.SPEED.at <= 3000 && !obdDemoAddr();
    }

    /** El odómetro del auto llegó por el escáner hace poco (PID A6): el kilometraje es el del tablero, no estimado. */
    boolean odoFromCar() {
        return act.escaner.obdOn() && Obd.ODO.has() && Obd.ODO.value > 0 && SystemClock.elapsedRealtime() - Obd.ODO.at < 120000
            && !obdDemoAddr();
    }

    /**
     * #52: kilometraje con el escáner OBD, sin internet. Si el auto entrega su odómetro (PID A6) se toma tal cual;
     * si no, se suma lo recorrido con la velocidad del escáner (la misma que usa el tablero, así que se aleja menos
     * del odómetro real que el GPS). Se llama con cada lectura del escáner y al volver a iGARAGE.
     */
    void odoFromObd() {
        double m = Obd.takeDistance();
        if (!act.escaner.obdOn() || obdDemoAddr()) return;
        if (odoFromCar()) {
            float km = Obd.ODO.value;
            if (Math.abs(km - act.prefs.getFloat("odo_base_km", -1)) >= 0.1f || act.prefs.getFloat("odo_gps_m", 0) != 0 || act.odoPending != 0) {
                act.odoPending = 0;
                act.prefs.edit().putFloat("odo_base_km", km).putFloat("odo_gps_m", 0).apply();
                updateOilBadge();
            }
            return;
        }
        if (m > 0 && act.mant.odoNeeded()) odoAdd((float) m);
    }

    /** Solo escucha el GPS en segundo plano si el recordatorio está activo. */
    // Lint (MissingPermission): sin permiso de ubicación la SecurityException se atrapa (el odómetro no avanza)
    @android.annotation.SuppressLint("MissingPermission")
    void startOdo() {
        boolean want = act.mant.odoNeeded();
        if (want == act.odoRunning) return;
        try {
            if (want) act.lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 10, act.odoListener);
            else act.lm.removeUpdates(act.odoListener);
            act.odoRunning = want;
        } catch (Throwable ignored) { Guard.soft(ignored); }
        act.odoLast = null;
    }

    void buildOilBadge(FrameLayout box, float oy, float ox) {
        View sep = new View(act);
        sep.setBackgroundColor(Main.BTN);
        act.place(box, sep, 166 + ox, 40 + oy, 1, 62);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(act);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = act.icon("water_drop", 13);
        ic.setAlpha(0.6f);
        top.addView(ic, new LinearLayout.LayoutParams((int) (13 * act.s), (int) (13 * act.s)));
        TextView t = act.tv("Aceite", 11, Main.MUTED, false);
        t.setPadding((int) (4 * act.s), 0, 0, 0);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        act.oilLblTv = t;
        act.oilIc = ic;
        col.addView(top);
        act.oilValTv = act.tv("", 14, Main.TEXT, true);
        act.oilValTv.setPadding(0, (int) (5 * act.s), 0, (int) (6 * act.s));
        col.addView(act.oilValTv);
        FrameLayout bar = new FrameLayout(act);
        act.oilBarBg = bar;
        bar.setBackground(act.round(Main.BTN, 2));
        act.oilBar = new View(act);
        bar.addView(act.oilBar, new FrameLayout.LayoutParams(0, -1));
        col.addView(bar, new LinearLayout.LayoutParams(-1, (int) (4 * act.s)));
        act.place(box, col, 176 + ox, 44 + oy, 88 - ox, 58);
        col.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.mant.badgeMenu(); } });
        updateOilBadge();
    }

    /** Barrita del mantenimiento debajo del velocímetro analógico o mixto (2.20.1): ícono, nombre, lo que falta y la barra. */
    void buildOilStrip(FrameLayout box, float x, float y, float w, float h) {
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(act.round(Main.BTN, 9));
        col.setPadding((int) (10 * act.s), (int) (4 * act.s), (int) (10 * act.s), (int) (5 * act.s));
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = act.icon("water_drop", 14);
        ic.setAlpha(0.7f);
        row.addView(ic, new LinearLayout.LayoutParams((int) (14 * act.s), (int) (14 * act.s)));
        TextView t = act.tv("Aceite", 12, Main.MUTED, false);
        t.setPadding((int) (6 * act.s), 0, (int) (6 * act.s), 0);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        act.oilLblTv = t;
        act.oilIc = ic;
        act.oilValTv = act.tv("", 13, Main.TEXT, true);
        act.oilValTv.setSingleLine(true);
        row.addView(act.oilValTv, new LinearLayout.LayoutParams(-2, -2));
        col.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout bar = new FrameLayout(act);
        act.oilBarBg = bar;
        bar.setBackground(act.round(Main.CARD, 2));
        act.oilBar = new View(act);
        bar.addView(act.oilBar, new FrameLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, (int) (3 * act.s));
        blp.topMargin = (int) (2 * act.s);
        col.addView(bar, blp);
        act.place(box, col, x, y, w, h);
        col.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.mant.badgeMenu(); } });
        updateOilBadge();
    }

    void updateOilBadge() {
        startOdo();
        act.faroUi.renderFaroMaint();
        // 2.20: con mantenimientos propios, el recuadro y la barra de arriba muestran el más próximo
        int ni = act.mant.nearestMaint();
        act.badgeTask = ni;
        if (ni >= 0) { act.mant.showTaskBadge(ni); return; }
        if (act.oilLblTv != null) { act.oilLblTv.setText(I18n.t("Aceite")); act.oilIc.setImageBitmap(act.asset("ic/water_drop.png")); }
        act.mant.setTopIcon("water_drop");
        if (act.topOilTv != null) {
            float l = oilNextKm() - odoKm();
            float iv = Math.max(1, act.prefs.getFloat("oil_interval_km", 5000));
            if (!oilOn()) { act.topOilTv.setText(I18n.t("Aceite: configurar")); act.topOilTv.setTextColor(Main.MUTED); }
            else if (Math.round(toUnit(l)) <= 0) { act.topOilTv.setText(I18n.t("¡Cambiar aceite!")); act.topOilTv.setTextColor(Main.RED); }
            else { act.topOilTv.setText(I18n.t("Aceite: " + fmtDist(l))); act.topOilTv.setTextColor(l < iv * 0.1f ? Main.RED : Main.TEXT); }
        }
        if (act.oilValTv == null) return;
        if (!oilOn()) {
            act.oilValTv.setText(I18n.t("Configurar"));
            act.oilValTv.setTextColor(Main.MUTED);
            act.oilBarBg.setVisibility(View.INVISIBLE);
            return;
        }
        float left = oilNextKm() - odoKm();
        float interval = Math.max(1, act.prefs.getFloat("oil_interval_km", 5000));
        act.oilBarBg.setVisibility(View.VISIBLE);
        if (Math.round(toUnit(left)) <= 0) {          // también si falta menos de medio km (no mostrar «0 km»)
            act.oilValTv.setText(I18n.t("¡Cambiar!"));
            act.oilValTv.setTextColor(Main.RED);
        } else {
            act.oilValTv.setText(fmtDist(left));
            act.oilValTv.setTextColor(left < interval * 0.1f ? Main.RED : Main.TEXT);
        }
        final float used = Math.max(0, Math.min(1, 1 - left / interval));
        act.oilBarBg.post(new Runnable() { public void run() {
            ViewGroup.LayoutParams lp = act.oilBar.getLayoutParams();
            lp.width = Math.max((int) (2 * act.s), (int) (act.oilBarBg.getWidth() * used));
            act.oilBar.setLayoutParams(lp);
            act.oilBar.setBackground(act.round(used >= 0.9f ? Main.RED : 0xFF2DBE6C, 2));
        }});
    }

    /** Toca el recuadro de aceite (o Ajustes → Tu vehículo). */
    void oilMenu() {
        if (!oilOn()) { oilSetup(); return; }
        float left = oilNextKm() - odoKm();
        String head = (odoFromCar() ? I18n.t("Kilometraje del auto (escáner OBD)") + ": " : I18n.t("Kilometraje estimado") + ": ≈ ")
            + fmtDist(odoKm()) + "\n"
            + I18n.t("Último cambio") + ": " + fmtDist(act.prefs.getFloat("oil_last_km", 0)) + "\n"
            + I18n.t("Próximo cambio") + ": " + fmtDist(oilNextKm())
            + "\n" + (Math.round(toUnit(left)) > 0 ? I18n.t("Faltan " + fmtDist(left)) : I18n.t("¡Ya toca!"));
        LinearLayout ht = new LinearLayout(act);
        ht.setOrientation(LinearLayout.VERTICAL);
        int hp = (int) (22 * act.s);
        ht.setPadding(hp, hp, hp, (int) (6 * act.s));
        ht.addView(act.tv("Cambio de aceite", 19, Main.TEXT, true));
        TextView hs = act.tv(head, 14, Main.MUTED, false);
        hs.setSingleLine(false);
        hs.setMaxLines(5);
        hs.setLineSpacing(3 * act.s, 1f);
        hs.setPadding(0, (int) (6 * act.s), 0, 0);
        ht.addView(hs);
        new TB(act, Main.dlg())
            .setCustomTitle(ht)
            .setItems(new String[]{"Ya hice el cambio de aceite", "Corregir el kilometraje actual", "Corregir el último cambio", "Cambiar cada cuánto se hace", "Desactivar el recordatorio"},
                new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    if (w == 0) oilDone();
                    else if (w == 1) askOdo(null);
                    else if (w == 2) askLast(null);
                    else if (w == 3) askInterval(null);
                    else { act.prefs.edit().putBoolean("oil_on", false).apply(); updateOilBadge(); if (act.settingsView != null) act.showSettings(act.settingsCat); }
                }})
            .setNegativeButton("Cerrar", null)
            .show();
    }

    /** Primera vez: kilometraje actual, cada cuánto y cuándo fue el último cambio. */
    void oilSetup() {
        new TB(act, Main.dlg())
            .setTitle("Recordatorio de cambio de aceite")
            .setMessage("iGARAGE no puede leer el kilometraje del tablero del carro. Escríbelo una vez y iGARAGE le irá sumando lo que recorras con el GPS, para avisarte cuando toque el cambio.\n\nDe vez en cuando puedes corregirlo con el valor real del tablero.")
            .setPositiveButton("Empezar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                askOilUnit(new Runnable() { public void run() {
                    askOdo(new Runnable() { public void run() {
                        askInterval(new Runnable() { public void run() {
                            askLast(new Runnable() { public void run() {
                                act.prefs.edit().putBoolean("oil_on", true).apply();
                                updateOilBadge();
                                act.toast(I18n.t("Próximo cambio") + ": " + fmtDist(oilNextKm()));
                                if (act.settingsView != null) act.showSettings(act.settingsCat);
                            }});
                        }});
                    }});
                }});
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /**
     * Unidad del tablero. En automático se decide por el idioma del sistema y casi todas las pantallas chinas vienen en
     * inglés de EE. UU. (= millas): por eso, antes de pedir números, se pregunta una vez y queda fija (issue #7).
     */
    void askOilUnit(final Runnable next) {
        // #87: con la unidad de los mantenimientos ya elegida (o la velocidad fija) no se pregunta
        if (!"same".equals(act.prefs.getString("maint_unit", "same")) || !"auto".equals(act.prefs.getString("speed_unit", "auto"))) { next.run(); return; }
        new TB(act, Main.dlg())
            .setTitle("¿Tu tablero marca kilómetros o millas?")
            .setItems(new String[]{"Kilómetros (km)", "Millas (mi)"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                // la del tablero queda fija para los mantenimientos (#87) y, como antes, también para la velocidad (#7)
                act.prefs.edit().putString("speed_unit", w == 1 ? "mph" : "kmh").putString("maint_unit", w == 1 ? "mi" : "km").apply();
                next.run();
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Kilometraje del último cambio de aceite, sin tocar el kilometraje actual. Avisa si queda por encima del actual. */
    void askLast(final Runnable next) {
        float def = act.prefs.contains("oil_last_km") ? toUnit(act.prefs.getFloat("oil_last_km", 0)) : toUnit(odoKm());
        act.mant.askNumber(I18n.t("¿A cuántos " + unit() + " fue el último cambio de aceite?"), def, new Main.NumCb() { public void on(float v) {
            saveLast(fromUnit(v), next);
        }});
    }

    void saveLast(final float km, final Runnable next) {
        final Runnable save = new Runnable() { public void run() {
            act.prefs.edit().putFloat("oil_last_km", km).putFloat("oil_snooze_km", 0).apply();
            updateOilBadge();
            if (next != null) next.run();
            else {
                act.toast(I18n.t("Próximo cambio") + ": " + fmtDist(oilNextKm()));
                if (act.settingsView != null) act.showSettings(act.settingsCat);
            }
        }};
        // Más de 100 km por encima del kilometraje actual: casi seguro es un error de unidad o de dígitos.
        if (act.prefs.contains("odo_base_km") && km > odoKm() + 100) {
            new TB(act, Main.dlg())
                .setTitle("Revisa el último cambio")
                .setMessage(I18n.t("El último cambio (" + fmtDist(km) + ") queda por encima del kilometraje actual (" + fmtDist(odoKm()) + "). ¿Lo escribiste en otra unidad?"))
                .setPositiveButton("Corregir", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { askLast(next); } })
                .setNegativeButton("Guardar igual", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { save.run(); } })
                .show();
        } else save.run();
    }

    void askOdo(final Runnable next) {
        act.mant.askNumber(I18n.t("Kilometraje actual del tablero") + " (" + unit() + ")", act.prefs.contains("odo_base_km") ? toUnit(odoKm()) : -1, new Main.NumCb() { public void on(float v) {
            act.prefs.edit().putFloat("odo_base_km", fromUnit(v)).putFloat("odo_gps_m", 0).apply();
            act.odoPending = 0;
            updateOilBadge();
            if (next != null) next.run(); else if (act.settingsView != null) act.showSettings(act.settingsCat);
        }});
    }

    void askInterval(final Runnable next) {
        float def = act.prefs.contains("oil_interval_km") ? toUnit(act.prefs.getFloat("oil_interval_km", 5000)) : (maintMiles() ? 3000 : 5000);
        act.mant.askNumber(I18n.t("¿Cada cuántos " + unit() + " cambias el aceite?"), def, new Main.NumCb() { public void on(float v) {
            if (v < 100) { act.toast("Escribe un número válido"); return; }
            act.prefs.edit().putFloat("oil_interval_km", fromUnit(v)).putFloat("oil_snooze_km", 0).apply();
            updateOilBadge();
            if (next != null) next.run(); else if (act.settingsView != null) act.showSettings(act.settingsCat);
        }});
    }

    /** «Ya lo hice»: confirma el kilometraje real y reinicia el conteo. */
    void oilDone() {
        act.mant.askNumber(I18n.t("Kilometraje del tablero al hacer el cambio") + " (" + unit() + ")", toUnit(odoKm()), new Main.NumCb() { public void on(float v) {
            float km = fromUnit(v);
            act.prefs.edit().putFloat("odo_base_km", km).putFloat("odo_gps_m", 0).putFloat("oil_last_km", km).putFloat("oil_snooze_km", 0).apply();
            act.odoPending = 0;
            updateOilBadge();
            act.toast(I18n.t("Próximo cambio") + ": " + fmtDist(oilNextKm()));
            if (act.settingsView != null) act.showSettings(act.settingsCat);
        }});
    }   // cerró el aviso sin elegir: se vuelve a mostrar la próxima vez que abra iGARAGE

    boolean oilAlert() {
        if (Main.oilLater || (act.oilDlg != null && act.oilDlg.isShowing())) return false;
        if (!oilOn() || !act.prefs.contains("odo_base_km")) return false;
        float now = odoKm();
        if (now < oilNextKm() || now < act.prefs.getFloat("oil_snooze_km", 0)) return false;
        act.oilDlg = new TB(act, Main.dlg())
            .setTitle("Es hora del cambio de aceite")
            .setMessage(I18n.t((odoFromCar() ? "El kilometraje del auto es " : "El kilometraje estimado es ≈ ") + fmtDist(now) + " y ya toca el cambio de aceite (cada " + fmtDist(act.prefs.getFloat("oil_interval_km", 5000)) + ").")
                + "\n\n" + I18n.t("¿Ya lo hiciste?"))
            .setPositiveButton("Ya lo hice", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { oilDone(); } })
            .setNegativeButton("Aún no", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                act.prefs.edit().putFloat("oil_snooze_km", odoKm() + (maintMiles() ? 60 / 0.621371f : 100)).apply();
            }})
            .setOnCancelListener(new DialogInterface.OnCancelListener() { public void onCancel(DialogInterface d) { Main.oilLater = true; } })
            .show();
        return true;
    }
}
