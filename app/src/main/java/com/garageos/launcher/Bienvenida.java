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
final class Bienvenida {
    final Main act;

    Bienvenida(Main act) { this.act = act; }

    /** Una sola vez por arranque del equipo (aunque Android vuelva a crear la actividad). */
    static boolean welcomeBootDone;

    boolean welcomeOn() {
        return act.prefs.getBoolean("welcome_on", false) && act.prefs.getBoolean("setup_done", false);
    }

    /** Al encender: como la app de encendido, solo en los primeros 4 minutos desde que arrancó el equipo. */
    void maybeWelcomeAtBoot() {
        if (welcomeBootDone) return;
        welcomeBootDone = true;
        if (!welcomeOn() || SystemClock.elapsedRealtime() > 4 * 60000L) return;
        long boot = System.currentTimeMillis() - SystemClock.elapsedRealtime();
        if (Math.abs(boot - act.prefs.getLong("welcome_boot", 0)) < 120000) return;   // ya salió en este arranque
        act.prefs.edit().putLong("welcome_boot", boot).apply();
        showWelcome(-1);
    }

    /** Muestra la bienvenida encima de todo (también de los Ajustes). freeze ≥ 0: quieta en ese instante (pruebas). */
    void showWelcome(long freeze) {
        removeWelcome();
        String g = act.greetingText();
        final Welcome w = new Welcome(act, g);
        w.freezeAt = freeze;
        if (freeze < 0 && act.prefs.getBoolean("welcome_voice", true)) {
            try { if (act.welcomeVoice != null) act.welcomeVoice.shutdown(); } catch (Throwable ignored) { Guard.soft(ignored); }
            final Welcome.Voice v = new Welcome.Voice(act, g + ".", I18n.loc);
            act.welcomeVoice = v;
            w.voice = v;
            w.onImpact = new Runnable() { public void run() { v.speak(); } };
        }
        w.onEnd = new Runnable() { public void run() { if (act.welcome == w) removeWelcome(); } };
        act.welcome = w;
        try { act.addContentView(w, new ViewGroup.LayoutParams(-1, -1)); }
        catch (Throwable e) { act.welcome = null; }
    }

    void removeWelcome() {
        Welcome w = act.welcome;
        act.welcome = null;
        if (w == null) return;
        try { ((ViewGroup) w.getParent()).removeView(w); } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    void maybeBootApp() {
        if (Main.bootAppDone) return;
        Main.bootAppDone = true;
        if (SystemClock.elapsedRealtime() > 4 * 60000L) return;
        runBootApp(2000);
    }

    /**
     * Muchas pantallas no se apagan del todo con el carro: se duermen. Al despertar después de un buen rato
     * (el carro estuvo apagado) también cuenta como «encender», si iGARAGE es lo que está a la vista.
     */
    long screenOffAt;

    void runBootApp(long delay) {
        final String comp = act.prefs.getString("boot_app", "");
        if (comp.length() == 0 || !act.prefs.getBoolean("setup_done", false)) return;
        if (act.welcome != null) delay = Math.max(delay, act.welcome.remaining() + 400);   // 2.38: primero termina la bienvenida
        act.h.postDelayed(new Runnable() { public void run() {
            if (act.isFinishing()) return;
            final ComponentName cn = ComponentName.unflattenFromString(comp);
            if (cn == null || !act.launchComponent(cn)) return;
            final boolean play = act.prefs.getBoolean("boot_play", false);
            if (play) bootPlay(cn.getPackageName());
            act.h.postDelayed(new Runnable() { public void run() {
                // si el usuario ya abrió otra cosa, no se le quita
                String now = act.topPackage();
                if (now != null && !now.equals(cn.getPackageName()) && !now.equals(act.getPackageName())) return;
                if (act.getPackageName().equals(now) && act.hasWindowFocus()) return;   // ya está en el inicio
                // 2.41: como la vuelta del Bluetooth (2.30): solo startActivity no traía iGARAGE al frente (comprobado en
                // los emuladores 4.1, 4.2, 6 y 14: se quedaba en la app abierta). Primero la tarea propia (REORDER_TASKS).
                try { ((android.app.ActivityManager) act.getSystemService(act.ACTIVITY_SERVICE)).moveTaskToFront(act.getTaskId(), 0); }
                catch (Throwable e) { BtBridge.log("Al encender, moveTaskToFront: " + e); }
                try {
                    act.startActivity(new Intent(act, Main.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                } catch (Throwable ignored) { Guard.soft(ignored); }
                BtBridge.log("Al encender: vuelta al inicio");
            }}, play ? 4500 : 3500);   // con «Reproducir al abrir», un poco más para que alcance a sonar
        }}, delay);
    }

    /**
     * #60 (VishwaPrabhathiya): con la app de música recién abierta al encender, le pide reproducir. Primero la tecla
     * ▶ dirigida a esa app (su receptor de teclas multimedia) y, si no suena, la tecla ▶ normal (la recibe la app
     * que tiene la sesión multimedia, que suele ser la que se acaba de abrir). Es PLAY, no play/pausa: si la app ya
     * empezó a sonar sola, no la pausa. Con Android Auto o CarPlay sonando no se toca nada (sonarían dos cosas).
     */
    void bootPlay(final String pkg) {
        final AudioManager am = (AudioManager) act.getSystemService(act.AUDIO_SERVICE);
        act.h.postDelayed(new Runnable() { public void run() {
            try {
                if (am.isMusicActive() || act.projectionActive()) return;
                long t = SystemClock.uptimeMillis();
                for (int a : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON);
                    i.setPackage(pkg);
                    i.putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(t, t, a, KeyEvent.KEYCODE_MEDIA_PLAY, 0));
                    act.sendBroadcast(i);
                }
                BtBridge.log("Al encender: ▶ a " + pkg);
            } catch (Throwable e) { Guard.log("Reproducir al abrir: " + e); }
        }}, 2200);
        act.h.postDelayed(new Runnable() { public void run() {
            try {
                if (am.isMusicActive() || act.projectionActive()) return;
                act.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
                BtBridge.log("Al encender: ▶ por tecla multimedia (" + pkg + " no sonó con la primera)");
            } catch (Throwable e) { Guard.log("Reproducir al abrir: " + e); }
        }}, 3400);
    }

    /** Tabla de compatibilidad: qué función sirve desde qué Android o marca de pantalla, y cómo está aquí. */
    void showCompat() {
        StringBuilder b = new StringBuilder();
        b.append(I18n.t("Esta pantalla:")).append(" Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ").append(Main.SDK).append(")")
         .append(" · ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL).append("\n");
        // «Android 8.1» → «8.1» (antes se comparaba con la palabra «Android» y el aviso salía en todas las pantallas)
        if (!android.os.Build.VERSION.RELEASE.startsWith(androidName(Main.SDK).replace("Android ", "").replace("W", "").replace("L", "")))
            b.append(I18n.t("Ojo: la pantalla dice Android " + android.os.Build.VERSION.RELEASE + ", pero por dentro es " + androidName(Main.SDK) + ".")).append("\n");
        b.append("\n");
        compatLine(b, "Inicio, mapa, clima, velocímetro", "Android 4.1+", true, null);
        compatLine(b, "Pista y carátula por Bluetooth", "Android 4.1+", true, act.clwBt ? "app Bluetooth de fábrica detectada" : "depende de la marca");
        compatLine(b, "Botón ▶ del inicio pasa el sonido a Bluetooth", "Pantallas Clinkway / Autochips", act.clwBt, act.clwBt ? "funciona aunque vengas de la radio" : "en otras marcas: «Abrir la app de música Bluetooth al conectar»");
        compatLine(b, "Pasar a Bluetooth al dar play en el celular (en prueba)", "Pantallas Clinkway / Autochips", act.clwBt, act.clwBt ? (act.btAutoOn() ? "activado" : "desactivado; en algunas pantallas no detecta el play del celular") : null);
        boolean fy = act.fytOn();
        compatLine(b, "Tema según las luces, batería y temperatura exterior", "Pantallas FYT (com.syu.ms)", fy,
            fy ? (Fyt.lights(act) >= 0 ? "luces detectadas" : "esta pantalla no informa las luces")
               : Fyt.detect(act) ? "pantalla FYT detectada: elígela en Tu vehículo → Equipo" : null);
        if (!Canal.PLAY) compatLine(b, "Carátula de Android Auto (Open Headunit)", "Android 4.1+ · accesibilidad", true, NotifArt.running ? "activada" : "falta activar la accesibilidad");
        compatLine(b, "Música de cualquier app (Spotify, YouTube…)", "Android 5+", Main.SDK >= 21, Main.SDK >= 21 ? (MediaListener.connected ? "activada" : "falta dar acceso a notificaciones") : "no disponible en " + androidName(Main.SDK));
        compatLine(b, "Android Auto con Open Headunit", "Android 4.1+ · cable USB", true, act.installed(Main.PKG_HUR) ? "Open Headunit instalado" : "falta instalar Open Headunit");
        compatLine(b, "Android Auto / CarPlay de la pantalla", "Si la pantalla lo trae", act.nativeProjectionApp() != null, act.nativeProjectionApp() != null ? act.labelOf(act.nativeProjectionApp()) : "no detectado");
        compatLine(b, "CarPlay", "Pantalla con CarPlay o adaptador USB", act.carPlayApp() != null, act.carPlayApp() != null ? act.labelOf(act.carPlayApp()) : "no detectado");
        compatLine(b, "Mapa en 3D (inclinado) y nombre de la calle", "Android 4.1+", true, LiveMapView.fileMap != null ? "nombre de la calle desde el mapa sin conexión" : "nombre de la calle por internet (Photon)");
        compatLine(b, "Mapa con internet seguro (TLS 1.2)", "Android 4.1+ (iGARAGE lo activa)", true, Main.SDK < 20 ? "en Android 4.x solo algunos servidores de mapas responden" : null);
        compatLine(b, "Instalar actualizaciones desde la app", "Android 4.1+", true, Main.SDK >= 26 ? "pide permiso «Instalar apps desconocidas»" : null);
        compatLine(b, "Íconos de Wi-Fi y Bluetooth arriba", "Android 4.1+", true, act.clwBt ? "Bluetooth: estado del celular desde la app de fábrica; toca para abrirla" : null);
        compatLine(b, "Tema según el modo oscuro del sistema", "Pantallas que lo cambian (p. ej. con las luces)", true,
            act.systemNight() ? "el sistema está en modo oscuro" : "el sistema está en modo claro");
        compatLine(b, "Copia de seguridad en un archivo (pantalla o USB)", "Android 4.1+", true, Main.SDK >= 29 ? "en Android 10+ la carpeta se elige con el selector de archivos" : null);
        compatLine(b, "Diseño vertical", "Pantallas en vertical (tipo Tesla)", true, act.vertical ? "en uso"
            : Main.canVertical(act.boxW, act.boxH) ? "se puede elegir en Ajustes → Pantalla de inicio → Diseño" : "esta pantalla es horizontal");
        b.append(I18n.t("Área útil de la pantalla:")).append(" ").append(act.boxW).append(" × ").append(act.boxH).append(" px\n");
        new TB(act, Main.dlg()).diag().setTitle("Compatibilidad").setMessage(b.toString().trim()).setPositiveButton("OK", null).show();
    }

    static void compatLine(StringBuilder b, String name, String needs, boolean ok, String note) {
        b.append(ok ? "✓ " : "✗ ").append(I18n.t(name)).append("\n     ").append(I18n.t("Requiere:")).append(" ").append(I18n.t(needs));
        if (note != null) b.append("\n     ").append(I18n.t("Aquí:")).append(" ").append(I18n.t(note));
        b.append("\n\n");
    }

    static String androidName(int api) {
        String[] n = {"4.1", "4.2", "4.3", "4.4", "4.4W", "5.0", "5.1", "6.0", "7.0", "7.1", "8.0", "8.1", "9", "10", "11", "12", "12L", "13", "14", "15", "16", "17"};
        int i = api - 16;
        return i >= 0 && i < n.length ? "Android " + n[i] : "API " + api;
    }

    void btHelp() {
        new TB(act, Main.dlg())
            .setTitle("Música Bluetooth")
            .setMessage("• Se corta al salir de la app Bluetooth: sal con el botón Inicio (la casita), no con Atrás. Atrás cierra la app de fábrica y con ella la música.\n\n• No suena hasta abrir la app Bluetooth: activa «Abrir la app de música Bluetooth al conectar el celular» (aquí mismo). Abre la app un instante y vuelve al inicio.\n\n• La canción no aparece en el inicio (Android 5 o más nuevo): activa «Música de cualquier app» arriba y dale acceso a notificaciones a iGARAGE.\n\n• Revisa en Ajustes → Accesos y apps que «Música Bluetooth» sea la app Bluetooth de tu pantalla.")
            .setPositiveButton("Entendido", null)
            .show();
    }

    void showGuardLog() {
        String t = Guard.read(act), soft = Guard.softReport();
        if (t == null && soft == null) { act.toast("No hay fallos registrados"); return; }
        if (t != null && t.length() > 6000) t = "…" + t.substring(t.length() - 6000);
        // errores que iGARAGE atrapó y siguió (antes no dejaban rastro): conteo de esta sesión, sin traducir
        t = (t == null ? "" : t) + (soft == null ? "" : "\n── Errores atrapados desde que se abrió iGARAGE ──\n" + soft);
        // el registro es para quien desarrolla iGARAGE: los avisos se guardan en español, sea cual sea el idioma elegido
        TextView v = act.tv(I18n.t("Registro técnico para enviar al desarrollador (se guarda en español).") + "\n\n" + t, 12, Main.TEXT, false);
        v.setSingleLine(false);
        v.setTextIsSelectable(true);
        v.setPadding((int) (16 * act.s), (int) (8 * act.s), (int) (16 * act.s), (int) (8 * act.s));
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.addView(v);
        new TB(act, Main.dlg())
            .setTitle("Registro de fallos")
            .setView(sv)
            .setPositiveButton("OK", null)
            .setNeutralButton("Borrar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                Guard.clear(act); act.toast("Registro borrado"); if (act.settingsView != null) act.showSettings(act.settingsCat); } })
            .show();
    }

    void catAbout(LinearLayout body) {
        LinearLayout c = act.personalizar.section(body, "iGARAGE");
        LinearLayout r = act.personalizar.rowBase(c, "iGARAGE · Auto Head Unit UI", "Gratis y de código abierto. Una nueva vida para las pantallas Android del carro.");
        ImageView logo = new ImageView(act);
        logo.setImageBitmap(act.asset("logo.png"));
        r.addView(logo, 0, new LinearLayout.LayoutParams((int) (56 * act.s), (int) (56 * act.s)));
        ((LinearLayout.LayoutParams) r.getChildAt(1).getLayoutParams()).leftMargin = (int) (14 * act.s);
        act.personalizar.row(c, "Versión", null, Updates.currentVersion(act), null);
        act.personalizar.row(c, "Android de la pantalla", "Real: " + androidName(Main.SDK) + " · ver qué funciona aquí", android.os.Build.VERSION.RELEASE + " (API " + Main.SDK + ")", new Runnable() { public void run() { showCompat(); } });
        act.personalizar.row(c, "Registro de fallos", "Cierres inesperados o bloqueos de iGARAGE en esta pantalla", Guard.read(act) == null && Guard.softReport() == null ? "Sin fallos" : "Ver",
            new Runnable() { public void run() { showGuardLog(); } });

        LinearLayout l = act.personalizar.section(body, "Créditos y licencias");
        act.personalizar.row(l, "Licencia", "GNU General Public License v3.0", null, null);
        act.personalizar.row(l, "Mapas", "© colaboradores de OpenStreetMap, OpenTopoMap, Esri", null, null);
        act.personalizar.row(l, "Clima", "Open-Meteo.com (CC BY 4.0)", null, null);
        act.personalizar.row(l, "Android Auto", "Open Headunit (GPL-3.0) · Android Auto es marca de Google", null, null);
        act.personalizar.row(l, "Códigos QR", "QR Code generator library · Project Nayuki (MIT)", null, null);
        act.personalizar.row(l, "Íconos", "Material Symbols (Apache 2.0)", null, null);
        act.personalizar.row(l, "Certificados raíz", "Mozilla CA (certifi, MPL-2.0)", null, null);
    }
}
