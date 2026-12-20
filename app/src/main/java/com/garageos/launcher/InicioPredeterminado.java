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
final class InicioPredeterminado {
    final Main act;

    InicioPredeterminado(Main act) { this.act = act; }


    /** Otras pantallas de inicio instaladas (el launcher de fábrica), sin iGARAGE ni la de emergencia de Ajustes. */
    List<ResolveInfo> otherHomes() {
        List<ResolveInfo> out = new ArrayList<ResolveInfo>();
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo r : act.getPackageManager().queryIntentActivities(i, 0)) {
                String p = r.activityInfo.packageName, n = r.activityInfo.name;
                if (act.getPackageName().equals(p) || p.startsWith("com.garageos.") || p.startsWith("com.garageos.") || n.endsWith("FallbackHome")
                        || "com.android.provision".equals(p) || r.priority < 0) continue;
                out.add(r);
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return out;
    }

    /** Abre el launcher de fábrica y deja de ser la elegida «Siempre» (si hay varias, pregunta cuál). */
    void openFactoryLauncher() {
        final List<ResolveInfo> homes = otherHomes();
        if (homes.isEmpty()) { act.toast("No encontré otra pantalla de inicio en este equipo"); return; }
        if (homes.size() == 1) { goHome(homes.get(0)); return; }
        PackageManager pm = act.getPackageManager();
        String[] names = new String[homes.size()];
        for (int k = 0; k < names.length; k++) names[k] = String.valueOf(homes.get(k).loadLabel(pm));
        new TB(act, Main.dlg()).setTitle("¿Cuál es el launcher de fábrica?")
            .setItems(names, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { goHome(homes.get(w)); } })
            .setNegativeButton("Cancelar", null).show();
    }

    void goHome(ResolveInfo r) {
        try { act.getPackageManager().clearPackagePreferredActivities(act.getPackageName()); } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            act.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Throwable e) { act.toast("No se pudo abrir"); }
    }

    void confirmDisableSelf() {
        final List<ResolveInfo> homes = otherHomes();
        if (homes.isEmpty()) {
            // sin otra pantalla de inicio, desactivar dejaría el equipo sin inicio
            act.toast("No encontré otra pantalla de inicio: iGARAGE no se puede desactivar en este equipo");
            return;
        }
        new TB(act, Main.dlg())
            .setTitle("¿Desactivar iGARAGE?")
            .setMessage("iGARAGE deja de ser la pantalla de inicio, ya no se abre al encender y vuelve el launcher de fábrica. No pide confirmaciones de Android, así que sirve aunque la pantalla haya quedado atrapada.\n\nPara volver a usarlo después: desinstálalo desde los ajustes de la pantalla e instálalo de nuevo.")
            .setPositiveButton("Desactivar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { disableSelf(homes.get(0)); } })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /**
     * Apaga iGARAGE sin ventanas del sistema: desactiva sus componentes (una app puede hacerlo con los suyos sin
     * permisos) para que Android y el firmware ya no puedan abrirlo, borra la elección «Siempre» y abre el de fábrica.
     */
    void disableSelf(ResolveInfo home) {
        PackageManager pm = act.getPackageManager();
        act.prefs.edit().putBoolean("home_guard", false).putBoolean("boot_open", false).apply();
        NotifArt.refresh();
        try { pm.clearPackagePreferredActivities(act.getPackageName()); } catch (Throwable ignored) { Guard.soft(ignored); }
        goHome(home);
        for (Class<?> c : new Class<?>[]{BootReceiver.class, FakeHome.class, Main.class}) {
            try {
                pm.setComponentEnabledSetting(new ComponentName(act, c), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        act.h.postDelayed(new Runnable() { public void run() { act.finish(); } }, 800);
    }

    void uninstallSelf() {
        try {
            act.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + act.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable e) { act.toast("No se pudo abrir el ajuste"); }
    }

    /** true si iGARAGE es la app que abre Android al encender y al tocar Inicio. */
    boolean isDefaultHome() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo r = act.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            return r != null && r.activityInfo != null && act.getPackageName().equals(r.activityInfo.packageName);
        } catch (Throwable e) {
            return true;
        }
    }

    /** Aviso: iGARAGE no es la pantalla de inicio (por eso al encender aparece el menú de fábrica). */
    boolean askDefaultHome(final Runnable after) {
        if (isDefaultHome()) return false;
        act.homeAsked = true;
        new TB(act, Main.dlg())
            .setTitle("iGARAGE aún no es tu pantalla de inicio")
            .setMessage("Por eso al encender el carro o al tocar Inicio aparece el menú de fábrica.\n\nToca «Fijar ahora», elige iGARAGE y luego «Siempre».")
            .setPositiveButton("Fijar ahora", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { makeDefaultHome(); if (after != null) after.run(); } })
            .setNegativeButton("Ahora no", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { if (after != null) after.run(); } })
            .setNeutralButton("No volver a preguntar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                act.prefs.edit().putBoolean("home_never", true).apply(); if (after != null) after.run(); } })
            .show();
        return true;
    }

    /** Android 10+: ventana del sistema para elegir la app de inicio. Android 4–9: lista «¿Qué app usar?». */
    void makeDefaultHome() {
        act.homeFixing = true;
        if (Main.SDK >= 29) {
            try { if (Modern.requestHomeRole(act, Main.REQ_HOME)) return; } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        act.toast("Elige iGARAGE y toca «Siempre»");
        PackageManager pm = act.getPackageManager();
        ComponentName fake = new ComponentName(act, FakeHome.class);
        try {
            pm.setComponentEnabledSetting(fake, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            act.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable e) {
            act.homeFixing = false;
            homeHelp();
        } finally {
            try { pm.setComponentEnabledSetting(fake, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }

    /** Al volver de elegir: confirma o explica cómo hacerlo a mano. */
    void homeResult() {
        if (!act.homeFixing) return;
        act.homeFixing = false;
        if (isDefaultHome()) act.toast("Listo: iGARAGE es tu pantalla de inicio");
        else homeHelp();
    }

    void homeHelp() {
        new TB(act, Main.dlg())
            .setTitle("Fijar iGARAGE a mano")
            .setMessage("Algunas pantallas no muestran la lista para elegir. Prueba así:\n\n1. Toca el botón Inicio (la casita) de la pantalla. Si pregunta qué app usar, elige iGARAGE → Siempre.\n2. Si no pregunta: en los ajustes de la pantalla busca Aplicaciones → Aplicaciones predeterminadas → Pantalla de inicio (o «App de inicio») y elige iGARAGE.\n3. Con Android 10 o más nuevo, no lo elijas desde el modo fábrica de la pantalla («Launcher», «Interfaz» o «UI»): en algunas marcas eso deja las demás apps sin poder abrirse. En Android 4 a 9 sí puedes usar esa opción.\n\nSi tu pantalla siempre vuelve a su menú de fábrica al encender, activa «Abrir iGARAGE al encender» en Ajustes → Sistema.")
            .setPositiveButton("Entendido", null)
            .show();
    }

    void openSlot(int idx) {
        String key = Main.SLOTS[idx][0];
        if (act.launchSaved(key)) return;
        if ("settings".equals(key)) {
            act.openSystemSettings();
            return;
        }
        ResolveInfo r = act.find(Main.SLOTS[idx][2], Main.SLOTS[idx][3]);
        if (r != null) {
            act.launch(r);
        } else {
            act.toast("No encontré la app de " + Main.SLOTS[idx][1] + ". Elígela de la lista.");
            pickFor(key, Main.SLOTS[idx][1]);
        }
    }

    void pickFor(final String key, String name) { pickFor(key, name, null); }

    void pickFor(final String key, String name, final Runnable after) {
        List<String[]> extra = new ArrayList<String[]>();
        extra.add(new String[]{"auto", "↺  Automático (por defecto)", "restart_alt"});
        if ("nav_app".equals(key)) extra.add(new String[]{"internal", "★  En el mapa de iGARAGE (integrada)", "navigation"});
        String[] pin = "nav_app".equals(key) ? Main.NAV_PKGS : "music_app".equals(key) ? Main.MUSIC_PKGS : null;
        act.carbonoUi.pickApp("¿Qué app abre «" + name + "»?", extra, pin, true, new Main.TargetCb() { public void on(String target) {
            if ("auto".equals(target)) {
                act.prefs.edit().remove(key).apply();
                act.toast("Restablecido");
            } else if ("internal".equals(target)) {
                act.prefs.edit().putString(key, "internal").apply();
                act.toast("Guardado: Navegación en el mapa");
            } else {
                String c = target.substring(4);
                act.prefs.edit().putString(key, c).apply();
                act.toast("Guardado: " + act.labelOf(c));
            }
            // si deja la navegación integrada, la ruta en curso se detiene (si no, el recuadro de guía quedaba en el mapa)
            if ("nav_app".equals(key) && !"internal".equals(act.prefs.getString("nav_app", null)) && Nav.active != null) {
                Nav.stop(act);
                // sin esto el recuadro de guía seguía en el mapa hasta tocarlo (Andrés, Picanto 16 nov.)
                LiveMapView.headingUp = act.prefs.getBoolean("map_heading", false);
                act.tarjetas.updateNavHud();
                if (act.liveMap != null) act.liveMap.invalidate();
            }
            act.refreshStates();
            if (after != null) after.run();
            else if (act.settingsView != null) act.showSettings(act.settingsCat);
        }});
    }

    void openAndroidAuto() {
        if (act.launchSaved("aa")) return;
        String chosen = act.prefs.getString("conn_app", null);
        if (chosen != null && act.launchPkg(chosen)) return;
        List<String> c = connCandidates();
        if (chosen == null && c.size() > 1) {
            chooseConnection(new Runnable() { public void run() { openAndroidAuto(); } });
            return;
        }
        if (c.size() == 1 && act.launchPkg(c.get(0))) return;
        // versión Play en Android 11+: Android no deja buscar APK en la memoria; se manda a la página de la app
        if (Canal.PLAY && Store.saf()) { hurHowTo(); return; }
        File apk = findApkOnUsb("revived");
        if (apk != null && compatible(apk)) {
            installFile(apk, "Open Headunit");
            return;
        }
        if (Canal.PLAY) { hurHowTo(); return; }
        new TB(act, Main.dlg())
            .setTitle("Android Auto")
            .setMessage("Esta pantalla no trae Android Auto integrado.\n\nInstala la app gratuita «Open Headunit» (github.com/andreknieriem/headunit-revived): copia su APK en la memoria USB o en Download y vuelve a tocar el botón. Luego conecta el celular por cable USB.")
            .setPositiveButton("Entendido", null)
            .setNeutralButton("Elegir app", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { pickFor("aa", "Android Auto"); }
            }).show();
    }

    static final String HUR_URL = "https://github.com/andreknieriem/headunit-revived";

    /** Versión Play: cómo conseguir Open Headunit (Play no deja que iGARAGE instale otras apps). */
    void hurHowTo() {
        new TB(act, Main.dlg())
            .setTitle("Android Auto")
            .setMessage("Esta pantalla no trae Android Auto integrado.\n\nInstala la app «Open Headunit»: está en Google Play y también gratis en su página de GitHub. Luego conecta el celular por cable USB.")
            .setPositiveButton("Ver la página", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { act.actualizaciones.linkDialog("Open Headunit", "Descárgala e instálala en esta pantalla.", HUR_URL); }
            })
            .setNegativeButton("Entendido", null)
            .setNeutralButton("Elegir app", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { pickFor("aa", "Android Auto"); }
            }).show();
    }

    // ── método de conexión del celular (lo elige el usuario) ──

    /** Apps de esta pantalla que pueden conectar el celular, en orden sugerido. */
    List<String> connCandidates() {
        List<String> out = new ArrayList<String>();
        if (act.installed(Main.PKG_HUR)) out.add(Main.PKG_HUR);
        String nat = act.nativeProjectionApp();
        if (nat != null && !out.contains(nat)) out.add(nat);
        for (String p : Main.CARPLAY_PKGS) if (act.installed(p) && !out.contains(p)) out.add(p);
        for (String p : Main.USB_HOGS) if (act.installed(p) && !out.contains(p)) out.add(p);
        return out;
    }

    String connDescription(String pkg) {
        if (Main.PKG_HUR.equals(pkg)) return "Android Auto por cable USB (necesita la app Android Auto en el celular)";
        if (pkg.startsWith("net.easyconn") || pkg.startsWith("com.carbit")) return "Espejo de pantalla (necesita la app CarbitLink en el celular)";
        return "Android Auto / CarPlay integrados en la pantalla";
    }

    void chooseConnection(final Runnable after) {
        final List<String> c = connCandidates();
        final List<String> items = new ArrayList<String>();
        for (String p : c) items.add(act.labelOf(p) + "\n" + connDescription(p));
        items.add("Otra app…");
        new TB(act, Main.dlg())
            .setTitle("¿Cómo quieres conectar tu celular?")
            .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (w == c.size()) { pickFor("aa", "Android Auto"); return; }
                    act.prefs.edit().putString("conn_app", c.get(w)).remove("aa").apply();
                    act.usbWarned = false;
                    act.toast("Conexión: " + act.labelOf(c.get(w)) + ". Cámbiala dejando presionado el botón.");
                    act.refreshStates();
                    if (act.settingsView != null) act.showSettings(act.settingsCat);
                    if (!Main.USB_HOG_SET.contains(c.get(w))) act.guardUsb();
                    if (after != null) after.run();
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    void openBrowser() {
        if (act.launchSaved("web")) return;
        for (String p : new String[]{"org.mozilla.firefox", "org.mozilla.fennec_fdroid", "com.opera.mini.native",
                "com.opera.browser", Main.PKG_WEB}) {
            if (act.launchPkg(p)) return;
        }
        // versión Play en Android 11+: Android no deja buscar APK en la memoria (se sigue con el navegador de fábrica)
        File apk = Canal.PLAY && Store.saf() ? null : findApkOnUsb("firefox", "navegador", "browser", "opera");
        if (apk != null && compatible(apk)) {
            installFile(apk, "el navegador");
            return;
        }
        if (apk != null) act.toast("«" + apk.getName() + "» necesita un Android más nuevo que el de esta pantalla. Abro el navegador de fábrica.");
        if (act.launchPkg("com.android.browser")) return;
        ResolveInfo r = act.find("navegador|browser|internet", "browser");
        if (r != null) { act.launch(r); return; }
        try {
            act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("http://www.google.com"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            act.toast("No encontré un navegador. Déjalo presionado para elegir uno.");
        }
    }

    /** true si el APK se puede instalar en esta versión de Android. */
    boolean compatible(File apk) {
        try {
            return act.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0) != null;
        } catch (Throwable e) {
            return true;
        }
    }

    boolean unknownSourcesOk() {
        if (Main.SDK >= 26) {
            try {
                if (Modern.canInstall(act)) return true;
                act.toast("Permite «Instalar apps desconocidas» para iGARAGE y vuelve a tocar.");
                return false;
            } catch (Throwable e) { return true; }
        }
        try {
            if (Settings.Secure.getInt(act.getContentResolver(), Settings.Secure.INSTALL_NON_MARKET_APPS) == 1) return true;
        } catch (Exception e) {
            return true; // si no se puede leer, deja que el instalador decida
        }
        act.toast("Activa «Orígenes desconocidos» y vuelve a tocar.");
        try {
            act.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
        return false;
    }

    void installFromAsset(final String asset, final String name) {
        if (act.installing || !unknownSourcesOk()) return;
        act.installing = true;
        act.toast("Preparando " + name + "…");
        new Thread(new Runnable() {
            public void run() {
                File out = null;
                try {
                    File dir = act.getExternalFilesDir(null);
                    if (dir == null) dir = act.getFilesDir();
                    dir.mkdirs();
                    out = new File(dir, new File(asset).getName());
                    InputStream in = act.getAssets().open(asset);
                    OutputStream os = new FileOutputStream(out);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                    os.close();
                    in.close();
                    out.setReadable(true, false);
                    dir.setExecutable(true, false);
                } catch (Exception e) {
                    out = null;
                }
                final File f = out;
                act.runOnUiThread(new Runnable() {
                    public void run() {
                        act.installing = false;
                        if (f == null) act.toast("No se pudo preparar " + name);
                        else installFile(f, name);
                    }
                });
            }
        }).start();
    }

    /**
     * true si el APK es iGARAGE (mismo paquete) y, cuando el equipo deja leer la firma, está firmado con la misma
     * llave que la app instalada. Si la firma no se puede leer, Android igual exige la misma llave para actualizar
     * un paquete ya instalado, así que basta con que el paquete coincida.
     */
    boolean verifyApk(File f) {
        try {
            PackageManager pm = act.getPackageManager();
            android.content.pm.PackageInfo a = pm.getPackageArchiveInfo(f.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (a == null || !act.getPackageName().equals(a.packageName)) return false;
            if (a.signatures == null || a.signatures.length == 0) return true;
            android.content.pm.PackageInfo me = pm.getPackageInfo(act.getPackageName(), PackageManager.GET_SIGNATURES);
            if (me.signatures == null || me.signatures.length == 0) return true;
            java.util.HashSet<String> mine = new java.util.HashSet<String>();
            for (android.content.pm.Signature sg : me.signatures) mine.add(sg.toCharsString());
            java.util.HashSet<String> theirs = new java.util.HashSet<String>();
            for (android.content.pm.Signature sg : a.signatures) theirs.add(sg.toCharsString());
            return mine.equals(theirs);
        } catch (Throwable e) {
            return false;
        }
    }

    void installFile(File f, String name) {
        if (Canal.PLAY) {   // Play no deja que la app instale otras apps: se instala con el administrador de archivos
            new TB(act, Main.dlg()).setTitle(name)
                .setMessage(I18n.t("Para instalarlo, abre «{}» con el administrador de archivos de la pantalla.").replace("{}", f.getAbsolutePath()))
                .setPositiveButton("OK", null).show();
        } else {
        if (!unknownSourcesOk()) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            if (Main.SDK >= 24) {
                i.setDataAndType(ApkProvider.share(f), "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                i.setDataAndType(Uri.fromFile(f), "application/vnd.android.package-archive");
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Exception e) {
            act.toast("No se pudo abrir el instalador para " + name);
        }
        }
    }

    File findApkOnUsb(String... keys) {
        String[] roots = {"/storage", "/mnt", "/mnt/media_rw", "/mnt/usb_storage", "/udisk", "/sdcard"};
        File dl = new File(android.os.Environment.getExternalStorageDirectory(), "Download");
        File hit0 = scanDir(dl, keys, 0);
        if (hit0 != null) return hit0;
        for (String r : roots) {
            File[] vols = new File(r).listFiles();
            if (vols == null) continue;
            for (File v : vols) {
                File hit = scanDir(v, keys, 2);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    File scanDir(File dir, String[] keys, int depth) {
        if (depth < 0 || dir == null || !dir.isDirectory()) return null;
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            String n = f.getName().toLowerCase(Main.ES);
            if (f.isFile() && n.endsWith(".apk")) {
                for (String k : keys) if (n.contains(k)) return f;
            }
        }
        for (File f : fs) {
            if (f.isDirectory() && !f.getName().startsWith(".") && !"Android".equals(f.getName())) {
                File hit = scanDir(f, keys, depth - 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }
}
