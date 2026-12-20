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
final class Mantenimiento {
    final Main act;

    Mantenimiento(Main act) { this.act = act; }


    // ───────────────────────── mantenimientos a medida (2.20) ─────────────────────────
    // Tareas propias además del aceite: cada X km, cada N meses o lo que llegue primero. Se guardan como JSON en
    // «maint»: t (plantilla) o n (nombre propio), km (intervalo, 0 = no), mo (meses, 0 = no), lkm (km de la última
    // vez), ld (fecha de la última vez, ms), sz / sd (aviso pospuesto hasta ese km / esa fecha).
    // 2.20.1: también cada N días o semanas: dd (intervalo en días) y tu ("d" o "w"); en ese caso mo = 0.
    // Por meses se sigue guardando en «mo» como antes, así que lo ya configurado no cambia.
    // En las plantillas, la columna de tiempo es meses ("12") o lleva unidad ("2w" = cada 2 semanas, "10d").

    static final String[][] MAINT_TEMPLATES = {
        {"air", "Filtro de aire", "15000", "12", "air"},
        {"fuelfilter", "Filtro de combustible", "40000", "0", "filter_alt"},
        {"plugs", "Bujías", "30000", "0", "electric_bolt"},
        {"brakes", "Pastillas de freno", "25000", "0", "album"},
        {"brakefluid", "Líquido de frenos", "0", "24", "opacity"},
        {"coolant", "Refrigerante", "40000", "24", "severe_cold"},
        {"belt", "Correa de distribución", "60000", "60", "settings"},
        {"rotation", "Rotación de llantas", "10000", "0", "autorenew"},
        {"align", "Alineación y balanceo", "10000", "6", "tire_repair"},
        {"battery", "Revisión de la batería", "0", "12", "battery_charging_full"},
        {"ac", "Aire acondicionado", "0", "12", "ac_unit"},
        {"insurance", "Seguro obligatorio (SOAT)", "0", "12", "verified_user"},
        {"inspection", "Revisión técnico-mecánica", "0", "12", "fact_check"},
        {"wash", "Lavado", "0", "2w", "local_car_wash"},
    };
    /** Íconos para elegir al crear un mantenimiento. */
    static final String[] MAINT_ICONS = {"build", "car_repair", "oil_barrel", "air", "filter_alt", "electric_bolt", "album", "opacity",
        "severe_cold", "thermostat", "settings", "autorenew", "tire_repair", "battery_charging_full", "ac_unit", "lightbulb",
        "local_gas_station", "local_car_wash", "cleaning_services", "handyman", "verified_user", "fact_check", "water_drop", "speed"};
    static final double MONTH_MS = 30.44 * 86400000d;

    List<org.json.JSONObject> maint() {
        List<org.json.JSONObject> out = new ArrayList<org.json.JSONObject>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(act.prefs.getString("maint", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return out;
    }

    void saveMaint(List<org.json.JSONObject> l) {
        org.json.JSONArray a = new org.json.JSONArray();
        for (org.json.JSONObject o : l) a.put(o);
        act.prefs.edit().putString("maint", a.toString()).apply();
        act.aceite.updateOilBadge();
    }

    String taskIcon(org.json.JSONObject o) {
        String ic = o.optString("ic", "");
        if (ic.length() > 0) return ic;
        String t = o.optString("t", "");
        for (String[] tp : MAINT_TEMPLATES) if (tp[0].equals(t)) return tp[4];
        return "build";
    }

    /** Cuadrícula de íconos de mantenimiento (2.20, Andrés): para reconocer cada uno sin leer. */
    void pickIcon(String cur, final Main.StrCb cb) {
        final android.app.AlertDialog[] dref = new android.app.AlertDialog[1];
        LinearLayout grid = new LinearLayout(act);
        grid.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * act.s);
        grid.setPadding(pad, pad / 2, pad, pad / 2);
        LinearLayout rowL = null;
        for (int i = 0; i < MAINT_ICONS.length; i++) {
            if (i % 6 == 0) { rowL = new LinearLayout(act); rowL.setGravity(Gravity.CENTER); grid.addView(rowL); }
            final String ic = MAINT_ICONS[i];
            FrameLayout cell = new FrameLayout(act);
            cell.setBackground(act.round(ic.equals(cur) ? Main.RED : Main.BTN, 14));
            ImageView iv = act.icon(ic, 26);
            if (ic.equals(cur)) iv.setColorFilter(Color.WHITE);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams((int) (26 * act.s), (int) (26 * act.s));
            ilp.gravity = Gravity.CENTER;
            cell.addView(iv, ilp);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (52 * act.s), (int) (52 * act.s));
            lp.setMargins((int) (5 * act.s), (int) (5 * act.s), (int) (5 * act.s), (int) (5 * act.s));
            rowL.addView(cell, lp);
            cell.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (dref[0] != null) try { dref[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                cb.on(ic);
            }});
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.addView(grid);
        dref[0] = new TB(act, Main.dlg()).setTitle("Elige un ícono").setView(sv).setNegativeButton("Cancelar", null).show();
    }

    String taskName(org.json.JSONObject o) {
        String n = o.optString("n", "");
        if (n.length() > 0) return n;
        String t = o.optString("t", "");
        for (String[] tp : MAINT_TEMPLATES) if (tp[0].equals(t)) return I18n.t(tp[1]);
        return I18n.t("Mantenimiento");
    }

    /** El odómetro estimado se necesita para el aceite o para alguna tarea por kilómetros. */
    boolean odoNeeded() {
        if (act.aceite.oilOn()) return true;
        for (org.json.JSONObject o : maint()) if (o.optDouble("km", 0) > 0) return true;
        return false;
    }

    double taskKmLeft(org.json.JSONObject o) { return o.optDouble("lkm", 0) + o.optDouble("km", 0) - act.aceite.odoKm(); }
    double taskDaysLeft(org.json.JSONObject o) {
        return (o.optLong("ld", 0) + taskDays(o) * 86400000d - System.currentTimeMillis()) / 86400000d;
    }

    /** Intervalo de tiempo en días (0 = no va por tiempo). */
    double taskDays(org.json.JSONObject o) {
        double dd = o.optDouble("dd", 0);
        return dd > 0 ? dd : o.optDouble("mo", 0) * MONTH_MS / 86400000d;
    }
    /** Unidad con la que se configuró: 'd' días, 'w' semanas, 'm' meses. */
    char taskUnit(org.json.JSONObject o) {
        if (o.optDouble("dd", 0) <= 0) return 'm';
        return "w".equals(o.optString("tu", "")) ? 'w' : 'd';
    }
    /** El número que escribió el usuario (en su unidad). */
    long taskTimeN(org.json.JSONObject o) {
        char u = taskUnit(o);
        return Math.round(u == 'm' ? o.optDouble("mo", 0) : u == 'w' ? o.optDouble("dd", 0) / 7 : o.optDouble("dd", 0));
    }
    void setTaskTime(org.json.JSONObject o, double n, char u) {
        try {
            o.remove("dd"); o.remove("tu");
            if (n <= 0) { o.put("mo", 0); return; }
            if (u == 'm') { o.put("mo", n); return; }
            o.put("mo", 0).put("dd", u == 'w' ? n * 7 : n).put("tu", String.valueOf(u));
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }
    /** Tiempo de una plantilla: "12" (meses), "2w" (semanas) o "10d" (días). */
    void setTaskTime(org.json.JSONObject o, String tp) {
        char u = 'm';
        if (tp.endsWith("w") || tp.endsWith("d")) { u = tp.charAt(tp.length() - 1); tp = tp.substring(0, tp.length() - 1); }
        setTaskTime(o, Double.parseDouble(tp), u);
    }
    static String timeText(long n, char u) {
        if (u == 'd') return n == 1 ? "cada día" : "cada " + n + " días";
        if (u == 'w') return n == 1 ? "cada semana" : "cada " + n + " semanas";
        return n == 1 ? "cada mes" : "cada " + n + " meses";
    }

    /** Qué tan cerca está (1 = recién hecho, 0 o menos = ya toca), por km o por fecha, lo que llegue primero. */
    double taskFrac(org.json.JSONObject o) {
        double f = 9;
        double km = o.optDouble("km", 0), days = taskDays(o);
        if (km > 0 && act.prefs.contains("odo_base_km")) f = Math.min(f, taskKmLeft(o) / km);
        if (days > 0) f = Math.min(f, taskDaysLeft(o) / days);
        return f;
    }

    String taskLeftText(org.json.JSONObject o) {
        double km = o.optDouble("km", 0), days = taskDays(o);
        boolean byKm = km > 0 && act.prefs.contains("odo_base_km");
        boolean useKm = byKm && (days <= 0 || taskKmLeft(o) / km <= taskDaysLeft(o) / days);
        if (taskFrac(o) <= 0) return I18n.t("¡Ya toca!");
        if (useKm) return act.aceite.fmtDist((float) taskKmLeft(o));
        long d = Math.round(Math.ceil(taskDaysLeft(o)));
        if (d >= 60) return I18n.t(I18n.integer(Math.round(d / 30.44)) + " meses");
        return I18n.t(I18n.integer(d) + (d == 1 ? " día" : " días"));
    }

    String taskEvery(org.json.JSONObject o) {
        double km = o.optDouble("km", 0);
        String a = km > 0 ? I18n.t("Cada " + act.aceite.fmtDist((float) km)) : "";
        long tn = taskTimeN(o);
        String b = taskDays(o) > 0 ? I18n.t(timeText(tn, taskUnit(o)).replace(String.valueOf(tn), I18n.integer(tn))) : "";
        if (a.length() > 0 && b.length() > 0) return a + " · " + b + " " + I18n.t("(lo primero)");
        return a.length() > 0 ? a : b.length() > 0 ? Character.toUpperCase(b.charAt(0)) + b.substring(1) : "";
    }

    /**
     * El mantenimiento que más se acerca (índice), o -1 si es el aceite o no hay tareas. El aceite compite con la
     * misma medida (fracción que falta), así que sin tareas propias todo se ve exactamente como antes.
     */
    int nearestMaint() {
        List<org.json.JSONObject> l = maint();
        if (l.isEmpty()) return -1;
        double best = act.aceite.oilOn() ? (act.aceite.oilNextKm() - act.aceite.odoKm()) / Math.max(1, act.prefs.getFloat("oil_interval_km", 5000)) : 99;
        int bi = -1;
        for (int i = 0; i < l.size(); i++) {
            double f = taskFrac(l.get(i));
            if (f < best) { best = f; bi = i; }
        }
        return bi;
    }
    void setTopIcon(String name) {
        if (act.topOilTv == null || name.equals(act.topIconName) && act.topOilTv.getCompoundDrawables()[0] != null) return;
        act.topIconName = name;
        android.graphics.drawable.BitmapDrawable di = new android.graphics.drawable.BitmapDrawable(act.getResources(), act.asset("ic/" + name + ".png"));
        di.setBounds(0, 0, (int) (14 * act.s), (int) (14 * act.s));
        if (Main.ICON != 0xFFFFFFFF) di.setColorFilter(Main.ICON, android.graphics.PorterDuff.Mode.SRC_IN);
        act.topOilTv.setCompoundDrawables(di, null, null, null);
    }

    void showTaskBadge(int i) {
        org.json.JSONObject o = maint().get(i);
        double f = taskFrac(o);
        String left = taskLeftText(o);
        boolean due = f <= 0, warn = f < 0.1;
        if (act.topOilTv != null) {
            setTopIcon(taskIcon(o));
            act.topOilTv.setText(due ? I18n.t("¡Toca: " + taskName(o) + "!") : taskName(o) + ": " + left);
            act.topOilTv.setTextColor(warn ? Main.RED : Main.TEXT);
        }
        if (act.oilValTv == null) return;
        act.oilLblTv.setText(taskName(o));
        act.oilIc.setImageBitmap(act.asset("ic/" + taskIcon(o) + ".png"));
        act.oilValTv.setText(left);
        act.oilValTv.setTextColor(warn ? Main.RED : Main.TEXT);
        act.oilBarBg.setVisibility(View.VISIBLE);
        final float used = (float) Math.max(0, Math.min(1, 1 - f));
        act.oilBarBg.post(new Runnable() { public void run() {
            ViewGroup.LayoutParams lp = act.oilBar.getLayoutParams();
            lp.width = Math.max((int) (2 * act.s), (int) (act.oilBarBg.getWidth() * used));
            act.oilBar.setLayoutParams(lp);
            act.oilBar.setBackground(act.round(used >= 0.9f ? Main.RED : 0xFF2DBE6C, 2));
        }});
    }

    /** Toque en el recuadro del inicio: el aceite o el mantenimiento que se esté mostrando. */
    void badgeMenu() {
        if (act.badgeTask >= 0 && act.badgeTask < maint().size()) taskMenu(act.badgeTask);
        else act.aceite.oilMenu();
    }

    /** Aviso en el inicio cuando toca una tarea. «Aún no»: otra vez en 100 km o en 7 días. */
    boolean maintAlert() {
        if (Main.maintLater || Main.oilLater || (act.oilDlg != null && act.oilDlg.isShowing())) return false;
        final List<org.json.JSONObject> l = maint();
        long now = System.currentTimeMillis();
        for (int i = 0; i < l.size(); i++) {
            final org.json.JSONObject o = l.get(i);
            if (taskFrac(o) > 0) continue;
            if (o.optDouble("sz", 0) > act.aceite.odoKm() || o.optLong("sd", 0) > now) continue;
            final int idx = i;
            act.oilDlg = new TB(act, Main.dlg())
                .setTitle(I18n.t("Es hora de: " + taskName(o)))
                .setMessage(I18n.t(taskEvery(o)) + "\n\n" + I18n.t("¿Ya lo hiciste?"))
                .setPositiveButton("Ya lo hice", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { taskDone(idx, null); } })
                .setNegativeButton("Aún no", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    try {
                        List<org.json.JSONObject> l2 = maint();
                        org.json.JSONObject t = l2.get(idx);
                        t.put("sz", act.aceite.odoKm() + (act.aceite.maintMiles() ? 60 / 0.621371f : 100));
                        t.put("sd", System.currentTimeMillis() + 7 * 86400000L);
                        saveMaint(l2);
                    } catch (Throwable ignored) { Guard.soft(ignored); }
                }})
                .setOnCancelListener(new DialogInterface.OnCancelListener() { public void onCancel(DialogInterface d) { Main.maintLater = true; } })
                .show();
            return true;
        }
        return false;
    }

    /** Ajustes → Tu vehículo → Otros mantenimientos. */
    void maintSection(LinearLayout body) {
        LinearLayout m = act.personalizar.section(body, "Otros mantenimientos");
        List<org.json.JSONObject> l = maint();
        for (int i = 0; i < l.size(); i++) {
            final int idx = i;
            org.json.JSONObject o = l.get(i);
            act.personalizar.rowIc(m, taskIcon(o), taskName(o), taskEvery(o), taskLeftText(o), new Runnable() { public void run() { taskMenu(idx); } });
        }
        act.personalizar.rowIc(m, "add_circle", "Agregar mantenimiento", "Filtros, bujías, frenos, correa, SOAT… Avisa por kilómetros, por tiempo o lo que llegue primero", null,
            new Runnable() { public void run() { addTask(); } });
    }

    void addTask() {
        final String[] names = new String[MAINT_TEMPLATES.length + 1];
        for (int i = 0; i < MAINT_TEMPLATES.length; i++) names[i] = I18n.t(MAINT_TEMPLATES[i][1]);
        names[MAINT_TEMPLATES.length] = I18n.t("Otro (escribe el nombre)");
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Agregar mantenimiento"))
            .setItems(names, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                final org.json.JSONObject o = new org.json.JSONObject();
                try {
                    if (w < MAINT_TEMPLATES.length) {
                        String[] tp = MAINT_TEMPLATES[w];
                        o.put("t", tp[0]).put("km", Double.parseDouble(tp[2]));
                        setTaskTime(o, tp[3]);
                        pickIcon(tp[4], new Main.StrCb() { public void on(String ic) {
                            try { o.put("ic", ic); } catch (Throwable ignored) { Guard.soft(ignored); }
                            taskSchedule(o, -1);
                        }});
                    } else {
                        act.askText(I18n.t("Nombre del mantenimiento"), "", new Main.TextCb() { public void on(String v) {
                            if (v.trim().length() == 0) return;
                            try { o.put("n", v.trim()).put("km", 10000).put("mo", 12); } catch (Throwable ignored) { Guard.soft(ignored); }
                            pickIcon("build", new Main.StrCb() { public void on(String ic) {
                                try { o.put("ic", ic); } catch (Throwable ignored) { Guard.soft(ignored); }
                                taskSchedule(o, -1);
                            }});
                        }});
                    }
                } catch (Throwable ignored) { Guard.soft(ignored); }
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    /** Cada cuánto: por km, por tiempo o lo que llegue primero; después, la última vez. idx = -1 si es nueva. */
    void taskSchedule(final org.json.JSONObject o, final int idx) {
        final double km0 = o.optDouble("km", 0), mo0 = taskDays(o);
        final long n0 = taskTimeN(o);
        final char u0 = taskUnit(o);
        int sel = km0 > 0 && mo0 > 0 ? 2 : mo0 > 0 ? 1 : 0;
        String[] opts = {I18n.t("Por kilómetros"), I18n.t("Por tiempo"), I18n.t("Lo que llegue primero")};
        new TB(act, Main.dlg()).raw()
            .setTitle(taskName(o))
            .setSingleChoiceItems(opts, sel, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, final int w) {
                d.dismiss();
                final Runnable askMonths = new Runnable() { public void run() {
                    if (w == 0) { setTaskTime(o, 0, 'm'); taskLast(o, idx); return; }
                    askTime(I18n.t("¿Cada cuánto tiempo?"), mo0 > 0 ? n0 : 12, mo0 > 0 ? u0 : 'm', new Main.TimeCb() { public void on(long n, char u) {
                        setTaskTime(o, n, u);
                        taskLast(o, idx);
                    }});
                }};
                if (w == 1) { try { o.put("km", 0); } catch (Throwable ignored) { Guard.soft(ignored); } askMonths.run(); return; }
                final Runnable askKm = new Runnable() { public void run() {
                    askNumber(I18n.t("¿Cada cuántos " + act.aceite.unit() + "?"), km0 > 0 ? act.aceite.toUnit((float) km0) : (act.aceite.maintMiles() ? 6000 : 10000), new Main.NumCb() { public void on(float v) {
                        if (v < 100) { act.toast("Escribe un número válido"); return; }
                        try { o.put("km", act.aceite.fromUnit(v)); } catch (Throwable ignored) { Guard.soft(ignored); }
                        askMonths.run();
                    }});
                }};
                // las tareas por km necesitan el kilometraje del tablero (el mismo del aceite)
                if (!act.prefs.contains("odo_base_km")) {
                    new TB(act, Main.dlg())
                        .setTitle("Kilometraje del tablero")
                        .setMessage("iGARAGE no puede leer el kilometraje del carro. Escríbelo una vez y iGARAGE le suma lo que recorras con el GPS.")
                        .setPositiveButton("Escribirlo", new DialogInterface.OnClickListener() { public void onClick(DialogInterface dd, int ww) {
                            act.aceite.askOilUnit(new Runnable() { public void run() { act.aceite.askOdo(askKm); } });
                        }})
                        .setNegativeButton("Cancelar", null)
                        .show();
                } else askKm.run();
            }})
            .show();
    }

    /** Última vez: kilometraje (si va por km) y fecha (si va por tiempo). */
    void taskLast(final org.json.JSONObject o, final int idx) {
        // En Android 4.x el selector de fecha avisa dos veces (al tocar Listo y al cerrarse): se guarda una sola vez
        final boolean[] saved = {false};
        final Runnable finish = new Runnable() { public void run() {
            if (saved[0]) return;
            saved[0] = true;
            try { o.remove("sz"); o.remove("sd"); } catch (Throwable ignored) { Guard.soft(ignored); }
            List<org.json.JSONObject> l = maint();
            if (idx >= 0 && idx < l.size()) l.set(idx, o); else l.add(o);
            saveMaint(l);
            act.toast(taskName(o) + ": " + taskLeftText(o));
            if (act.settingsView != null) act.showSettings(act.settingsCat);
        }};
        final Runnable askDate = new Runnable() { public void run() {
            if (taskDays(o) <= 0) { finish.run(); return; }
            act.pickDate("¿Cuándo fue la última vez?", o.optLong("ld", 0), new Main.LongCb() { public void on(long when) {
                try { o.put("ld", Math.min(System.currentTimeMillis(), when)); } catch (Throwable ignored) { Guard.soft(ignored); }
                finish.run();
            }});
        }};
        if (o.optDouble("km", 0) > 0) {
            float def = o.has("lkm") ? act.aceite.toUnit((float) o.optDouble("lkm", 0)) : act.aceite.toUnit(act.aceite.odoKm());
            askNumber(I18n.t("¿A cuántos " + act.aceite.unit() + " fue la última vez?"), def, new Main.NumCb() { public void on(float v) {
                try { o.put("lkm", act.aceite.fromUnit(v)); } catch (Throwable ignored) { Guard.soft(ignored); }
                askDate.run();
            }});
        } else askDate.run();
    }

    void taskMenu(final int idx) {
        final List<org.json.JSONObject> l = maint();
        if (idx < 0 || idx >= l.size()) return;
        final org.json.JSONObject o = l.get(idx);
        StringBuilder head = new StringBuilder(taskEvery(o));
        if (o.optDouble("km", 0) > 0) head.append("\n").append(I18n.t("Última vez")).append(": ").append(act.aceite.fmtDist((float) o.optDouble("lkm", 0)));
        if (taskDays(o) > 0 && o.optLong("ld", 0) > 0)
            head.append(o.optDouble("km", 0) > 0 ? " · " : "\n" + I18n.t("Última vez") + ": ").append(I18n.sdf("d MMM yyyy").format(new Date(o.optLong("ld", 0))));
        head.append("\n").append(taskFrac(o) <= 0 ? I18n.t("¡Ya toca!") : I18n.t("Faltan " + taskLeftText(o)));
        LinearLayout ht = new LinearLayout(act);
        ht.setOrientation(LinearLayout.VERTICAL);
        int hp = (int) (22 * act.s);
        ht.setPadding(hp, hp, hp, (int) (6 * act.s));
        LinearLayout tt = new LinearLayout(act);
        tt.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ti = act.icon(taskIcon(o), 24);
        ti.setColorFilter(Main.RED);
        tt.addView(ti, new LinearLayout.LayoutParams((int) (24 * act.s), (int) (24 * act.s)));
        TextView tn = act.tv(taskName(o), 19, Main.TEXT, true);
        tn.setPadding((int) (10 * act.s), 0, 0, 0);
        tt.addView(tn);
        ht.addView(tt);
        TextView hs = act.tv(head.toString(), 14, Main.MUTED, false);
        hs.setSingleLine(false);
        hs.setMaxLines(5);
        hs.setLineSpacing(3 * act.s, 1f);
        hs.setPadding(0, (int) (6 * act.s), 0, 0);
        ht.addView(hs);
        new TB(act, Main.dlg())
            .setCustomTitle(ht)
            .setItems(new String[]{"Ya lo hice", "Cambiar cada cuánto", "Corregir la última vez", "Cambiar el nombre", "Cambiar el ícono", "Borrar"},
                new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    if (w == 0) taskDone(idx, null);
                    else if (w == 1) taskSchedule(o, idx);
                    else if (w == 2) taskLast(o, idx);
                    else if (w == 3) act.askText(I18n.t("Nombre del mantenimiento"), taskName(o), new Main.TextCb() { public void on(String v) {
                        if (v.trim().length() == 0) return;
                        try { o.put("n", v.trim()); } catch (Throwable ignored) { Guard.soft(ignored); }
                        l.set(idx, o); saveMaint(l); if (act.settingsView != null) act.showSettings(act.settingsCat);
                    }});
                    else if (w == 4) pickIcon(taskIcon(o), new Main.StrCb() { public void on(String ic) {
                        try { o.put("ic", ic); } catch (Throwable ignored) { Guard.soft(ignored); }
                        l.set(idx, o); saveMaint(l); if (act.settingsView != null) act.showSettings(act.settingsCat);
                    }});
                    else new TB(act, Main.dlg())
                        .setTitle(I18n.t("¿Borrar «" + taskName(o) + "»?"))
                        .setPositiveButton("Borrar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface dd, int ww) {
                            l.remove(idx); saveMaint(l); if (act.settingsView != null) act.showSettings(act.settingsCat);
                        }})
                        .setNegativeButton("Cancelar", null)
                        .show();
                }})
            .setNegativeButton("Cerrar", null)
            .show();
    }

    /** «Ya lo hice»: si va por km confirma el kilometraje; la fecha es hoy. */
    void taskDone(final int idx, final Runnable next) {
        final List<org.json.JSONObject> l = maint();
        if (idx < 0 || idx >= l.size()) return;
        final org.json.JSONObject o = l.get(idx);
        final Runnable save = new Runnable() { public void run() {
            try { o.put("ld", System.currentTimeMillis()); o.remove("sz"); o.remove("sd"); } catch (Throwable ignored) { Guard.soft(ignored); }
            l.set(idx, o);
            saveMaint(l);
            act.toast(taskName(o) + ": " + taskLeftText(o));
            if (act.settingsView != null) act.showSettings(act.settingsCat);
            if (next != null) next.run();
        }};
        if (o.optDouble("km", 0) > 0) {
            askNumber(I18n.t("Kilometraje del tablero al hacerlo") + " (" + act.aceite.unit() + ")", act.aceite.toUnit(act.aceite.odoKm()), new Main.NumCb() { public void on(float v) {
                float km = act.aceite.fromUnit(v);
                try { o.put("lkm", km); } catch (Throwable ignored) { Guard.soft(ignored); }
                // de paso corrige el kilometraje estimado con el real del tablero
                act.prefs.edit().putFloat("odo_base_km", km).putFloat("odo_gps_m", 0).apply();
                act.odoPending = 0;
                save.run();
            }});
        } else save.run();
    }

    /**
     * Campo de texto para las ventanas. La actividad usa un tema oscuro y las ventanas siguen el tema de iGARAGE:
     * en modo claro el texto y la pista salían blancos sobre fondo blanco (visto en la 2.13 de prueba).
     */
    android.widget.EditText field() {
        android.widget.EditText et = new android.widget.EditText(act);
        et.setTextColor(Main.LIGHT ? 0xFF1A1A1A : Color.WHITE);
        et.setHintTextColor(Main.LIGHT ? 0xFF7A808A : 0xFFA0A6B0);
        // 2.21: recuadro redondeado del color del tema (antes, la raya del sistema, distinta en cada Android)
        et.setBackground(act.round(Main.INNER, 14));
        et.setPadding((int) (16 * act.s), (int) (12 * act.s), (int) (16 * act.s), (int) (12 * act.s));
        et.setTextSize(TypedValue.COMPLEX_UNIT_PX, 18 * act.s * Main.FONT);
        return et;
    }

    /** Número + unidad (días, semanas o meses) en un solo diálogo. */
    // Lint (ResourceType): los id 1000–1002 son de los botones de este RadioGroup armado en código, no de recursos
    @android.annotation.SuppressLint("ResourceType")
    void askTime(String title, long def, char unit, final Main.TimeCb cb) {
        final android.widget.EditText et = field();
        et.setSingleLine(true);
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(def));
        et.setSelection(et.getText().length());
        final android.widget.RadioGroup rg = new android.widget.RadioGroup(act);
        rg.setOrientation(LinearLayout.HORIZONTAL);
        final char[] units = {'d', 'w', 'm'};
        String[] names = {"Días", "Semanas", "Meses"};
        for (int i = 0; i < 3; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(new android.view.ContextThemeWrapper(act,
                Main.LIGHT ? android.R.style.Theme_DeviceDefault_Light : android.R.style.Theme_DeviceDefault));
            rb.setId(1000 + i);
            rb.setText(I18n.t(names[i]));
            rb.setTextColor(Main.LIGHT ? 0xFF1A1A1A : Color.WHITE);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_PX, 15 * act.s * Main.FONT);
            rb.setPadding(rb.getPaddingLeft(), 0, (int) (14 * act.s), 0);
            rg.addView(rb, new android.widget.RadioGroup.LayoutParams(-2, -2));
            if (units[i] == unit) rb.setChecked(true);
        }
        if (rg.getCheckedRadioButtonId() == -1) rg.check(1002);
        LinearLayout wrap = new LinearLayout(act);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * act.s);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = (int) (10 * act.s);
        wrap.addView(rg, rlp);
        new TB(act, Main.dlg())
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                try {
                    long v = Long.parseLong(et.getText().toString().replaceAll("[^0-9]", ""));
                    int i = Math.max(0, Math.min(2, rg.getCheckedRadioButtonId() - 1000));
                    char u = units[i];
                    long maxV = u == 'd' ? 3650 : u == 'w' ? 520 : 240;
                    if (v < 1 || v > maxV) throw new NumberFormatException();
                    cb.on(v, u);
                } catch (Throwable e) { act.toast("Escribe un número válido"); }
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    void askNumber(String title, float def, final Main.NumCb cb) {
        final android.widget.EditText et = field();
        et.setSingleLine(true);
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (def >= 0) { et.setText(String.valueOf(Math.round(def))); et.setSelection(et.getText().length()); }
        FrameLayout wrap = new FrameLayout(act);
        int pad = (int) (20 * act.s);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et);
        new TB(act, Main.dlg())
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                try {
                    float v = Float.parseFloat(et.getText().toString().replaceAll("[^0-9]", ""));
                    if (v < 0 || v > 5000000) throw new NumberFormatException();
                    cb.on(v);
                } catch (Throwable e) { act.toast("Escribe un número válido"); }
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }
}
