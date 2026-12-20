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
final class EscanerObd {
    final Main act;

    EscanerObd(Main act) { this.act = act; }

    VehiclePanel.Handle vhandle;
    String obdPageKey = "";
    final java.util.HashSet<String> critShown = new java.util.HashSet<String>();

    static final String[][] OBD_PAGES = {
        {"obd", "Escáner OBD-II"}, {"obd_conn", "Conexión"}, {"obd_alerts", "Alertas"}, {"obd_codes", "Códigos de falla"},
        {"obd_live", "Datos en vivo"}, {"obd_ai", "Inteligencia artificial"}, {"obd_adv", "Avanzado"},
    };

    boolean obdOn() { return act.prefs.getBoolean("obd_on", false); }

    ObdDialogs obdDialogs() {
        if (act.obdDlg == null) act.obdDlg = new ObdDialogs(act, new Runnable() { public void run() { obdChanged(); } });
        return act.obdDlg;
    }

    /** Después de un cambio hecho en una ventana del escáner: redibuja Ajustes y el panel o la pestaña. */
    void obdChanged() {
        if (act.settingsView != null && act.settingsCat == Main.C_VEHICLE) act.showSettings(Main.C_VEHICLE);
        attachVehicle();
    }

    boolean vehicleLeft() {
        String side = act.prefs.getString("obd_panel_side", "auto");
        return "left".equals(side) || ("auto".equals(side) && act.playerLeft);
    }

    final VehiclePanel.Host vhost = new VehiclePanel.Host() {
        public void openSettings(String sub) { act.settingsSub = sub; act.showSettings(Main.C_VEHICLE); }
        public void openChart(String key) { openObdChart(key); }
        public ObdDialogs dialogs() { return obdDialogs(); }
        public View backdrop() { return act.root; }
        public void onClosed() { }
    };

    /** Pone (o quita) el panel y la pestaña del borde según el ajuste; van encima del tema y debajo de Ajustes. */
    void attachVehicle() {
        if (act.root == null) return;
        boolean wasOpen = act.vpanel != null && act.vpanel.isOpen();
        if (vhandle != null) { act.root.removeView(vhandle); vhandle = null; }
        if (act.vpanel != null) { act.vpanel.closeNow(); act.root.removeView(act.vpanel); act.vpanel = null; }
        if (!obdOn() || act.root.getWidth() <= 0 || act.s <= 0) return;
        boolean left = vehicleLeft();
        act.vpanel = new VehiclePanel(act, act.s, act.root.getWidth() / act.s, act.root.getHeight() / act.s, left, vhost);
        int at = act.settingsView != null && act.settingsView.getParent() == act.root ? act.root.indexOfChild(act.settingsView) : -1;
        if (at >= 0) act.root.addView(act.vpanel, at, new FrameLayout.LayoutParams(-1, -1));
        else act.root.addView(act.vpanel, new FrameLayout.LayoutParams(-1, -1));
        if (act.prefs.getBoolean("obd_handle", true)) {
            vhandle = new VehiclePanel.Handle(act, act.s, left, new Runnable() { public void run() { openVehiclePanel(); } });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (26 * act.s), (int) (120 * act.s));
            lp.gravity = (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL;
            at = act.settingsView != null && act.settingsView.getParent() == act.root ? act.root.indexOfChild(act.settingsView) : -1;
            if (at >= 0) act.root.addView(vhandle, at, lp);
            else act.root.addView(vhandle, lp);
        }
        if (wasOpen) act.vpanel.open();
    }

    /** Abre el panel del vehículo; con el monitor apagado lleva a sus ajustes. */
    void openVehiclePanel() {
        if (!obdOn()) { act.settingsSub = null; act.showSettings(Main.C_VEHICLE); act.toast(I18n.t("Enciende el monitor del motor en «Escáner OBD-II»")); return; }
        if (act.settingsView != null) act.closeSettings();
        act.cajon.closeDrawer();
        if (act.vpanel == null) attachVehicle();
        if (act.ppanel != null && act.ppanel.isOpen()) act.ppanel.closeNow();
        if (act.vpanel != null) act.vpanel.open();
    }

    void openObdChart(String key) {
        try { act.startActivity(new Intent(act, ObdActivity.class).putExtra("chart", key)); } catch (Throwable e) { act.toast("No se pudo abrir la app"); }
    }

    String obdStateText() {
        if (!Obd.running()) return I18n.t(act.prefs.contains("obd_addr") ? "Apagado" : "Elige tu escáner");
        if (Obd.status == Obd.LIVE) return I18n.t("En vivo") + (Obd.vin != null ? " · VIN " + Obd.vin : "");
        if (Obd.statusMsg.length() > 0) return I18n.t(Obd.statusMsg);
        return I18n.t("Conectando…");
    }

    String obdStructure() {
        StringBuilder b = new StringBuilder(act.settingsSub == null ? "" : act.settingsSub).append(Obd.running()).append(Obd.status == Obd.LIVE);
        if ("obd_codes".equals(act.settingsSub) || "obd".equals(act.settingsSub)) b.append(Obd.dtcs).append(Obd.pending).append(Obd.lastDtcCheck > 0);
        if ("obd_alerts".equals(act.settingsSub) || "obd".equals(act.settingsSub)) synchronized (Obd.alerts) { for (Obd.Alert a : Obd.alerts) b.append(a.key).append(a.level); }
        if ("obd_live".equals(act.settingsSub)) for (Obd.Sensor x : Obd.ALL) if (x.has()) b.append(x.key);
        return b.toString();
    }

    String obdLiveValue(String key) {
        if ("status".equals(key)) return obdStateText();
        Obd.Sensor x = ObdDialogs.sensorOf(key);
        return x == null ? null : x.has() ? x.text() + " " + x.unit : "—";
    }

    /** Fila cuyo valor se actualiza solo (estado o un dato del motor). */
    void liveRow(LinearLayout card, String title, String sub, String key, Runnable onClick) {
        act.personalizar.row(card, title, sub, obdLiveValue(key), onClick);
        LinearLayout r = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
        if (r.getChildCount() > 1 && r.getChildAt(1) instanceof TextView) act.obdLive.put(key, (TextView) r.getChildAt(1));
    }

    Runnable obdGo(final String sub) {
        return new Runnable() { public void run() { act.settingsSub = sub; act.showSettings(Main.C_VEHICLE); } };
    }

    void settingsBack() {
        if (act.settingsSub != null && act.settingsSub.startsWith("obd_guide:")) act.settingsSub = "obd_guide";
        else if ("obd_guide".equals(act.settingsSub)) act.settingsSub = obdOn() ? "obd" : null;
        else act.settingsSub = "obd".equals(act.settingsSub) ? null : "obd";
        act.showSettings(Main.C_VEHICLE);
    }

    /** Encabezado de una subpágina: volver y el título. */
    void obdHeader(LinearLayout body) {
        String title = "", back = "Tu vehículo";
        for (String[] pg : OBD_PAGES) if (pg[0].equals(act.settingsSub)) title = pg[1];
        if (!"obd".equals(act.settingsSub)) back = "Escáner OBD-II";
        boolean raw = false;
        if ("obd_guide".equals(act.settingsSub)) { title = "Guía del escáner"; back = obdOn() ? "Escáner OBD-II" : "Tu vehículo"; }
        else if (act.settingsSub != null && act.settingsSub.startsWith("obd_guide:")) {
            ObdGuide.Section g = ObdGuide.get(act, act.settingsSub.substring(10));
            title = g != null ? g.title : "";
            raw = true;                                    // el título de la guía ya viene en el idioma elegido
            back = "Guía del escáner";
        }
        TextView b = act.tv("‹  " + I18n.t(back), 14, Main.RED, true);
        b.setPadding((int) (4 * act.s), (int) (2 * act.s), (int) (12 * act.s), (int) (6 * act.s));
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { settingsBack(); } });
        body.addView(b, new LinearLayout.LayoutParams(-2, -2));
        TextView t = act.tv(raw ? "" : title, 24, Main.TEXT, true);
        if (raw) { t.setText(title); t.setSingleLine(false); }
        t.setPadding((int) (4 * act.s), 0, 0, (int) (14 * act.s));
        body.addView(t);
    }

    void obdPage(LinearLayout body, String sub) {
        final ObdDialogs d = obdDialogs();
        if (sub.startsWith("obd_guide")) { guidePage(body, sub); return; }   // se lee también con el monitor apagado
        obdPageKey = obdStructure();
        Obd.addListener(act.obdSettingsL);
        if (!obdOn() && !"obd_ai".equals(sub) && !"obd_adv".equals(sub)) {
            LinearLayout c = act.personalizar.section(body, "Monitor del motor");
            act.personalizar.toggle(c, "Monitor del motor", "Está apagado: enciéndelo para conectar el escáner", false,
                new Main.IntCb() { public void on(int i) { d.turnOn(); }});
            return;
        }
        if ("obd".equals(sub)) {
            LinearLayout gu = act.personalizar.section(body, "Guía");
            act.personalizar.row(gu, "Guía del escáner", "Qué comprar, cómo conectarlo y qué significa cada cosa · sin internet", null, obdGo("obd_guide"));
            LinearLayout st = act.personalizar.section(body, "Estado");
            act.personalizar.row(st, "Escáner", null, ObdDialogs.deviceName(act), obdGo("obd_conn"));
            liveRow(st, "Conexión", null, "status", obdGo("obd_conn"));
            act.personalizar.row(st, "Abrir el panel del vehículo", "Medidores, alertas y códigos encima del tema que tengas", null,
                new Runnable() { public void run() { openVehiclePanel(); } });
            List<Obd.Alert> al;
            synchronized (Obd.alerts) { al = new ArrayList<Obd.Alert>(Obd.alerts); }
            int nc = Obd.dtcs.size();
            for (String x : Obd.pending) if (!Obd.dtcs.contains(x)) nc++;
            LinearLayout dg = act.personalizar.section(body, "Diagnóstico");
            act.personalizar.row(dg, "Alertas", "Qué vigila iGARAGE y cuándo avisa por voz",
                al.isEmpty() ? I18n.t("Todo normal") : I18n.t(al.size() == 1 ? "1 activa" : al.size() + " activas"), obdGo("obd_alerts"));
            act.personalizar.row(dg, "Códigos de falla", "Qué significan y qué hacer; borrarlos con el motor apagado",
                nc == 0 ? I18n.t(Obd.lastDtcCheck > 0 ? "Ninguno" : "—") : String.valueOf(nc), obdGo("obd_codes"));
            act.personalizar.row(dg, "Datos en vivo", "Cada dato que entrega tu auto, con gráficos", null, obdGo("obd_live"));
            LinearLayout mo = act.personalizar.section(body, "Más");
            act.personalizar.row(mo, "Inteligencia artificial", "Opcional: explica los códigos para tu auto en particular",
                I18n.t(DtcInfo.aiReady(act) ? "Configurada" : "Sin configurar"), obdGo("obd_ai"));
            act.personalizar.row(mo, "Avanzado", "Motor, protocolo, panel y escaneo completo", null, obdGo("obd_adv"));
        } else if ("obd_conn".equals(sub)) {
            LinearLayout c = act.personalizar.section(body, "Escáner");
            act.personalizar.row(c, "Escáner", "Bluetooth emparejado, Wi-Fi (IP y puerto), cable USB o un auto simulado para probar", ObdDialogs.deviceName(act),
                new Runnable() { public void run() { d.pickAdapter(); } });
            act.personalizar.row(c, "Buscar escáneres Bluetooth cercanos", "Empareja el escáner sin salir de iGARAGE (clave 1234 o 0000)", null,
                new Runnable() { public void run() { d.discover(); } });
            // 2.31 (#51): escáner por cable USB (pantallas cuyo Bluetooth no ve el escáner, como muchas FYT)
            act.personalizar.row(c, "Escáner por cable USB", "Cable ELM327 USB (chips CH340, FTDI, PL2303 o CP2102)", null,
                new Runnable() { public void run() { d.pickUsb(); } });
            liveRow(c, "Conexión", null, "status", new Runnable() { public void run() { d.reconnect(); } });
            act.personalizar.row(c, "Reconectar", null, null, new Runnable() { public void run() { d.reconnect(); } });
            LinearLayout o = act.personalizar.section(body, "Al encender");
            act.personalizar.toggle(o, "Conectar al iniciar iGARAGE", "Las alertas funcionan aunque estés en otra app (con una notificación fija)",
                act.prefs.getBoolean("obd_autostart", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_autostart", i == 1).apply(); act.showSettings(Main.C_VEHICLE); }});
            LinearLayout h2 = act.personalizar.section(body, "Ayuda");
            act.personalizar.row(h2, "Cómo conectar el escáner", null, null, new Runnable() { public void run() {
                new TB(act, Main.dlg()).setTitle("Cómo conectar el escáner")
                    .setMessage("1. Enchufa el escáner ELM327 en el conector OBD (bajo el volante) y pon el contacto.\n2. Bluetooth: emparéjalo con la clave 1234 o 0000. Wi-Fi: conecta la pantalla a la red del escáner y escribe su IP y puerto (casi siempre 192.168.0.10:35000). Cable USB: conéctalo a la pantalla y acepta el permiso que pide Android.\n3. Elígelo arriba en «Escáner».")
                    .setNegativeButton("Cerrar", null).show(); }});
            act.personalizar.row(h2, "Registro de la conexión", "Lo que respondió el escáner (para reportar un problema)", null,
                new Runnable() { public void run() { d.showLog(); } });
        } else if ("obd_alerts".equals(sub)) {
            LinearLayout now = act.personalizar.section(body, "Ahora");
            List<Obd.Alert> al;
            synchronized (Obd.alerts) { al = new ArrayList<Obd.Alert>(Obd.alerts); }
            if (al.isEmpty()) act.personalizar.row(now, "Todo normal por ahora", null, null, null);
            for (final Obd.Alert a : al) act.personalizar.row(now, a.title(), a.advice(), I18n.t(a.level == Obd.CRIT ? "Alerta" : "Aviso"),
                new Runnable() { public void run() { d.showAlert(a); } });
            LinearLayout av = act.personalizar.section(body, "Avisos");
            act.personalizar.toggle(av, "Avisos por voz", "Habla aunque estés en Waze o con música", act.prefs.getBoolean("obd_voice", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("obd_voice", i == 1).apply(); Obd.reloadPrefs(act); act.showSettings(Main.C_VEHICLE); }});
            act.personalizar.toggle(av, "Abrir el panel con una alerta grave", "Por ejemplo, el motor muy caliente o la batería que no carga",
                act.prefs.getBoolean("obd_panel_auto", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_panel_auto", i == 1).apply(); act.showSettings(Main.C_VEHICLE); }});
            act.personalizar.toggle(av, "Subida rápida del refrigerante", "Más de 4 °C por minuto con el motor caliente",
                act.prefs.getBoolean("obd_alert_coolant_rise", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_alert_coolant_rise", i == 1).apply(); Obd.reloadPrefs(act); act.showSettings(Main.C_VEHICLE); }});
            act.personalizar.toggle(av, "Códigos de falla nuevos (aviso por voz)", null,
                act.prefs.getBoolean("obd_alert_dtc", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_alert_dtc", i == 1).apply(); Obd.reloadPrefs(act); act.showSettings(Main.C_VEHICLE); }});
            LinearLayout th = act.personalizar.section(body, "Cuándo avisa cada dato");
            for (final Obd.Sensor x : ObdDialogs.alertSensors(act.prefs)) act.personalizar.row(th, I18n.t(x.label), null, ObdDialogs.limits(x),
                new Runnable() { public void run() { d.editAlert(x); } });
        } else if ("obd_codes".equals(sub)) {
            List<String> codes = new ArrayList<String>(Obd.dtcs);
            for (String x : Obd.pending) if (!codes.contains(x)) codes.add(x);
            LinearLayout c = act.personalizar.section(body, "Códigos guardados en el auto");
            if (codes.isEmpty()) act.personalizar.row(c, Obd.lastDtcCheck > 0 ? "El auto no tiene códigos guardados" : "Se revisan al conectar y cada 30 segundos", null, null, null);
            for (final String code : codes) {
                DtcInfo.Entry e = DtcInfo.get(act, code);
                boolean pend = !Obd.dtcs.contains(code);
                String what = e.es != null ? e.es : e.en != null ? e.en : DtcInfo.system(code);
                act.personalizar.row(c, code, what, I18n.t(pend ? "Pendiente" : e.severity >= 3 ? "Grave" : e.severity == 1 ? "Leve" : "Revisar"),
                    new Runnable() { public void run() { d.showCode(code); } });
            }
            if (Obd.mil) act.personalizar.row(c, "Luz del motor encendida", "El computador del motor confirmó una falla", null, null);
            // 2.47 (Reddit): también con códigos solo pendientes; el modo 04 borra los confirmados y los pendientes
            if (!codes.isEmpty() || Obd.mil) {
                LinearLayout b = act.personalizar.section(body, "Borrar");
                act.personalizar.row(b, "Borrar códigos", "Con el motor apagado y el contacto puesto. Anota los códigos antes: no se puede deshacer", null,
                    new Runnable() { public void run() { d.confirmClear(); } });
            }
            String rd = Scan.readiness(Obd.status01);
            if (rd != null) {
                LinearLayout m = act.personalizar.section(body, "Monitores de emisiones");
                act.personalizar.row(m, rd, "✓ listo · ✗ aún no termina su prueba (normal después de borrar códigos o desconectar la batería).", null, null);
            }
        } else if ("obd_live".equals(sub)) {
            LinearLayout c = act.personalizar.section(body, "Datos del motor");
            int n = 0;
            for (final Obd.Sensor x : Obd.ALL) {
                if (!x.has()) continue;
                n++;
                liveRow(c, I18n.t(x.label) + (x.pid == -2 ? " (" + I18n.t("calculado") + ")" : ""), null, x.key,
                    new Runnable() { public void run() { openObdChart(x.key); } });
            }
            if (n == 0) act.personalizar.row(c, Obd.status == Obd.LIVE ? "Esperando datos" : "Conecta el escáner para ver los datos", null, null, null);
            LinearLayout g = act.personalizar.section(body, "Gráficos");
            act.personalizar.row(g, "Gráficos en vivo", "Hasta 3 datos a la vez, de 1 a 30 minutos", null, new Runnable() { public void run() { openObdChart("coolant"); } });
        } else if ("obd_ai".equals(sub)) {
            final String[] pr = DtcInfo.preset(act);
            LinearLayout c = act.personalizar.section(body, "Proveedor");
            act.personalizar.row(c, "Proveedor", null, I18n.t(pr[1]), new Runnable() { public void run() { d.pickProvider(); } });
            act.personalizar.row(c, "API key", "La tuya: cada consulta la cobra tu proveedor", ObdDialogs.mask(act.prefs.getString("ai_key", "")),
                new Runnable() { public void run() { d.askKey(); } });
            act.personalizar.row(c, "Modelo", null, DtcInfo.model(act).length() > 0 ? DtcInfo.model(act) : I18n.t("elegir…"),
                new Runnable() { public void run() { d.pickModel(); } });
            if ("custom".equals(pr[0])) act.personalizar.row(c, "Dirección de la API", null, DtcInfo.baseUrl(act).length() > 0 ? DtcInfo.baseUrl(act) : "—",
                new Runnable() { public void run() { d.askUrl(); } });
            LinearLayout pv = act.personalizar.section(body, "Privacidad");
            act.personalizar.row(pv, "Qué se envía", "Solo el código, el vehículo que escribas y los datos del motor de ese momento; nunca tu ubicación. Las respuestas se guardan en la pantalla", null, null);
            act.personalizar.row(pv, "Tu vehículo (para la IA)", "Marca, modelo, año, motor y caja", act.prefs.getString("obd_vehicle", "").length() > 0 ? act.prefs.getString("obd_vehicle", "") : "—",
                new Runnable() { public void run() { d.askVehicle(); } });
            act.personalizar.toggle(pv, "Enviar el VIN a la IA", "Identifica tu auto de forma única. Apagado por defecto", act.prefs.getBoolean("obd_ai_vin", false), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("obd_ai_vin", i == 1).apply(); act.showSettings(Main.C_VEHICLE); }});
            LinearLayout t = act.personalizar.section(body, "Probar");
            act.personalizar.row(t, "Probar la IA", "Pregunta por un código de ejemplo", null, new Runnable() { public void run() { d.testAi(); } });
            if (act.prefs.getString("ai_key", "").length() > 0) act.personalizar.row(t, "Borrar la API key", null, null, new Runnable() { public void run() {
                act.prefs.edit().remove("ai_key").apply(); act.showSettings(Main.C_VEHICLE); }});
        } else if ("obd_adv".equals(sub)) {
            LinearLayout m = act.personalizar.section(body, "Motor");
            act.personalizar.row(m, "Cilindrada del motor", "Para calcular el consumo en motores sin sensor MAF",
                String.format(java.util.Locale.US, "%.1f L", act.prefs.getFloat("obd_displacement", 2.4f)), new Runnable() { public void run() { d.askDisplacement(); } });
            act.personalizar.row(m, "Protocolo", "Automático casi siempre; fuerza uno si el escáner no lo detecta", ObdDialogs.protocolName(act.prefs.getString("obd_protocol", "auto")),
                new Runnable() { public void run() { d.pickProtocol(); } });
            // #77: algunos ELM327 clon no entienden varios datos por consulta; se detecta solo, pero se puede apagar a mano
            final boolean multiBad = act.prefs.getString("obd_multi_bad", "").length() > 0
                && act.prefs.getString("obd_multi_bad", "").equals(act.prefs.getString("obd_addr", "demo"));
            act.personalizar.toggle(m, "Leer varios datos por consulta", multiBad
                    ? "Tu escáner no lo entiende: iGARAGE lee de a un dato. Actívalo para volver a probar"
                    : "Más rápido. Apágalo si tu escáner se desconecta a cada rato",
                act.prefs.getBoolean("obd_multi", true) && !multiBad, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_multi", i == 1).remove("obd_multi_bad").apply();
                    d.reconnect(); }});
            LinearLayout ve = act.personalizar.section(body, "Velocímetro");
            act.personalizar.toggle(ve, "Usar la velocidad del escáner", "Con el escáner conectado, el inicio muestra la velocidad del carro en vez de la del GPS: más exacta y sin retraso",
                act.prefs.getBoolean("obd_speed", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_speed", i == 1).apply(); act.showSpeed(); act.showSettings(Main.C_VEHICLE); }});
            // Solo en iGARAGE Prueba: ver el velocímetro con el auto simulado, para probar sin escáner
            if (act.getPackageName().endsWith(".debug"))
                act.personalizar.toggle(ve, "Prueba: usar también el auto simulado", "Solo en iGARAGE Prueba. Elige «Auto simulado» en Conexión y mira el inicio",
                    act.prefs.getBoolean("obd_speed_demo", false), new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putBoolean("obd_speed_demo", i == 1).apply(); act.showSpeed(); act.showSettings(Main.C_VEHICLE); }});
            LinearLayout pn = act.personalizar.section(body, "Panel del vehículo");
            final String[] sides = {"auto", "left", "right"};
            act.personalizar.segmented(pn, "Lado del panel", "Automático: del lado del reproductor (el del conductor)", new String[]{"Automático", "Izquierda", "Derecha"},
                Math.max(0, java.util.Arrays.asList(sides).indexOf(act.prefs.getString("obd_panel_side", "auto"))), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putString("obd_panel_side", sides[i]).apply(); attachVehicle(); act.celular.attachPhone(); act.showSettings(Main.C_VEHICLE); }});
            act.personalizar.toggle(pn, "Pestaña en el borde", "Toca o desliza la pestaña para abrir el panel. Sin ella, ábrelo con un botón de la barra",
                act.prefs.getBoolean("obd_handle", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("obd_handle", i == 1).apply(); attachVehicle(); act.showSettings(Main.C_VEHICLE); }});
            LinearLayout sc = act.personalizar.section(body, "Diagnóstico");
            act.personalizar.row(sc, "Escanear todo lo que entrega el auto", "Informe de cada dato estándar y los propios de la marca. Solo lee", null,
                new Runnable() { public void run() { d.scanAll(); } });
            if (Obd.report != null) act.personalizar.row(sc, "Ver el último informe", null, null, new Runnable() { public void run() { d.showReport(); } });
        }
    }

    // ── Guía del escáner (2.26): textos ya traducidos en assets/guide (ObdGuide), sin internet ──

    /** Fila con textos que ya vienen en el idioma elegido (no pasan por I18n.t). */
    private void rowRaw(LinearLayout card, String title, String sub, final Runnable onClick) {
        LinearLayout r = act.personalizar.rowBase(card, "", null);
        LinearLayout col = (LinearLayout) r.getChildAt(0);
        ((TextView) col.getChildAt(0)).setText(title);
        if (sub != null && sub.length() > 0) {
            TextView st = act.tv("", 12, Main.MUTED, false);
            st.setText(sub);
            st.setSingleLine(false);
            st.setPadding(0, (int) (3 * act.s), 0, 0);
            col.addView(st);
        }
        if (onClick != null) {
            ImageView ch = act.icon("chevron_right", 20);
            ch.setAlpha(0.6f);
            r.addView(ch, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onClick.run(); } });
        }
    }

    TextView guideText(String text, float size, int color, boolean medium) {
        TextView v = act.tv("", size, color, medium);
        // en árabe cada párrafo va de derecha a izquierda aunque empiece con una palabra latina (Groq, Claude…)
        v.setText("ar".equals(I18n.lang) ? "\u200F" + text : text);
        v.setSingleLine(false);
        v.setEllipsize(null);
        v.setLineSpacing(4 * act.s, 1f);
        return v;
    }

    void guidePage(LinearLayout body, String sub) {
        if ("obd_guide".equals(sub)) {
            LinearLayout c = act.personalizar.section(body, "Guía");
            for (final ObdGuide.Section g : ObdGuide.load(act))
                rowRaw(c, g.title, g.sub, obdGo("obd_guide:" + g.id));
            return;
        }
        String id = sub.substring(10);
        ObdGuide.Section g = ObdGuide.get(act, id);
        if (g == null) { act.settingsSub = "obd_guide"; act.showSettings(Main.C_VEHICLE); return; }
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(act.round(Main.CARD, 16));
        card.setPadding((int) (20 * act.s), (int) (16 * act.s), (int) (20 * act.s), (int) (8 * act.s));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.bottomMargin = (int) (10 * act.s);
        body.addView(card, clp);
        List<ObdGuide.Item> acts = new ArrayList<ObdGuide.Item>();
        for (ObdGuide.Item it : g.items) {
            if (it.type == ObdGuide.ACTION) { acts.add(it); continue; }
            if (it.type == ObdGuide.SUBHEAD) {
                TextView h = guideText(it.text, 15, Main.TEXT, true);
                h.setPadding(0, (int) ((card.getChildCount() > 0 ? 10 : 0) * act.s), 0, (int) (8 * act.s));
                card.addView(h);
            } else if (it.type == ObdGuide.BULLET) {
                LinearLayout r = new LinearLayout(act);
                boolean rtl = "ar".equals(I18n.lang);
                TextView dot = guideText("•", 14, Main.RED, true);
                dot.setPadding(rtl ? (int) (10 * act.s) : 0, 0, rtl ? 0 : (int) (10 * act.s), 0);
                TextView bt = guideText(it.text, 14, Main.SOFT, false);
                if (rtl) bt.setGravity(Gravity.RIGHT);
                if (!rtl) r.addView(dot);
                r.addView(bt, new LinearLayout.LayoutParams(0, -2, 1f));
                if (rtl) r.addView(dot);                       // la viñeta, a la derecha
                r.setPadding(rtl ? 0 : (int) (4 * act.s), 0, rtl ? (int) (4 * act.s) : 0, (int) (8 * act.s));
                card.addView(r);
            } else {
                TextView pt = guideText(it.text, 14, Main.SOFT, false);
                pt.setPadding(0, 0, 0, (int) (10 * act.s));
                card.addView(pt);
            }
        }
        if (!acts.isEmpty()) {
            int h = body.getChildCount();
            LinearLayout a = act.personalizar.section(body, "");
            body.removeViewAt(h);                              // sin encabezado: los botones van justo debajo del texto
            for (final ObdGuide.Item it : acts) rowRaw(a, it.text, null, guideAction(it.action));
        }
        final ObdGuide.Section nx = ObdGuide.next(act, id);
        if (nx != null) {
            LinearLayout n = act.personalizar.section(body, "Siguiente");
            rowRaw(n, nx.title, nx.sub, obdGo("obd_guide:" + nx.id));
        }
    }

    Runnable guideAction(final String action) {
        if ("demo".equals(action)) return new Runnable() { public void run() {
            String cur = act.prefs.getString("obd_addr", "");
            // con un escáner real ya elegido no se cambia sin preguntar: se lleva a Conexión, donde se elige a propósito
            if (cur.length() > 0 && !"demo".equals(cur)) { act.settingsSub = "obd_conn"; act.showSettings(Main.C_VEHICLE); return; }
            obdDialogs().choose("demo", I18n.t("Auto simulado"));
            act.settingsSub = "obd"; act.showSettings(Main.C_VEHICLE); }};
        if ("panel".equals(action)) return new Runnable() { public void run() { openVehiclePanel(); } };
        if (action.startsWith("obd")) return obdGo(action);
        return null;
    }
}
