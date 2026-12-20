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
final class Copias {
    final Main act;

    Copias(Main act) { this.act = act; }

    boolean askedBackupRead;

    /** Selector de archivos de Android (4.4+), para guardar o abrir la copia en cualquier carpeta o memoria. */
    Intent backupDocIntent(boolean create) {
        if (Main.SDK < 19) return null;
        Intent i = new Intent(create ? "android.intent.action.CREATE_DOCUMENT" : "android.intent.action.OPEN_DOCUMENT");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(create ? "application/json" : "*/*");
        if (create) i.putExtra(Intent.EXTRA_TITLE, Backup.name());
        try { return act.getPackageManager().resolveActivity(i, 0) != null ? i : null; } catch (Throwable e) { return null; }
    }

    void backupSave() {
        // Android 6 a 9: permiso para escribir en la memoria (en Android 10+ se usa el selector de archivos)
        if (Main.SDK >= 23 && Main.SDK <= 28 && act.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            act.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, Main.REQ_BACKUP_W);
            return;
        }
        backupSave0();
    }

    void backupSave0() {
        if (act.isFinishing()) return;
        final List<File> roots = new ArrayList<File>();
        final List<String> items = new ArrayList<String>();
        roots.add(Backup.primary());
        items.add(I18n.t("Memoria de la pantalla") + "\n" + new File(Backup.primary(), Backup.DIR).getAbsolutePath());
        for (File u : Backup.removable(act)) {
            roots.add(u);
            items.add(I18n.t("Memoria USB") + "  ·  " + u.getName() + "\n" + u.getAbsolutePath());
        }
        final Intent doc = backupDocIntent(true);
        if (doc != null) items.add(I18n.t("Elegir otra carpeta…"));
        if (items.size() == 1) { backupWrite(roots.get(0)); return; }
        new TB(act, Main.dlg()).raw().wide()
            .setTitle(I18n.t("¿Dónde guardar la copia?"))
            .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w < roots.size()) backupWrite(roots.get(w));
                else try { act.startActivityForResult(doc, Main.REQ_BACKUP_CREATE); } catch (Throwable e) { act.toast("No se pudo abrir el selector de archivos"); }
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    void backupWrite(final File root) {
        new Thread(new Runnable() { public void run() {
            File f = null;
            String err = null;
            try { f = Backup.save(act, root, Backup.name(), Backup.build(act)); }
            catch (Throwable e) { err = String.valueOf(e.getMessage() != null ? e.getMessage() : e); }
            final File ff = f;
            final String fe = err;
            act.h.post(new Runnable() { public void run() { backupSaved(ff != null ? ff.getAbsolutePath() : null, fe, root.equals(Backup.primary())); } });
        }}).start();
    }

    void backupSaved(String where, String err, boolean onScreen) {
        if (act.isFinishing()) return;
        if (where == null) {
            new TB(act, Main.dlg()).raw()
                .setTitle(I18n.t("No se pudo guardar la copia"))
                .setMessage(I18n.t("Esa memoria no dejó escribir el archivo. Prueba con otra memoria o con «Elegir otra carpeta…».") + "\n\n" + err)
                .setPositiveButton("OK", null).show();
            return;
        }
        act.prefs.edit().putLong("backup_last", System.currentTimeMillis()).apply();
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("Copia guardada"))
            .setMessage(I18n.t("Se guardó en:") + "\n" + where + (onScreen
                ? "\n\n" + I18n.t("Al restablecer la pantalla de fábrica también se puede borrar su memoria: guarda otra copia en una USB para tenerla a salvo.")
                : ""))
            .setPositiveButton("OK", null).show();
        if (act.settingsView != null) act.showSettings(act.settingsCat);
    }

    /** Guardar o abrir la copia con el selector de archivos de Android. */
    void backupDocument(final Uri uri, final boolean create) {
        new Thread(new Runnable() { public void run() {
            String text = null, err = null;
            try {
                if (create) Backup.write(act.getContentResolver().openOutputStream(uri), Backup.build(act));
                else text = new String(Backup.readAll(act.getContentResolver().openInputStream(uri)), "UTF-8");
            } catch (Throwable e) { err = String.valueOf(e.getMessage() != null ? e.getMessage() : e); }
            final String ft = text, fe = err;
            act.h.post(new Runnable() { public void run() {
                if (act.isFinishing()) return;
                if (fe != null) {
                    new TB(act, Main.dlg()).raw().setTitle(I18n.t(create ? "No se pudo guardar la copia" : "No se pudo leer el archivo"))
                        .setMessage(fe).setPositiveButton("OK", null).show();
                } else if (create) {
                    act.prefs.edit().putLong("backup_last", System.currentTimeMillis()).apply();
                    act.toast("Copia guardada");
                    if (act.settingsView != null) act.showSettings(act.settingsCat);
                } else confirmRestore(ft);
            }});
        }}).start();
    }

    void backupRestore() {
        if (!(Canal.PLAY && Store.saf()) && Main.SDK >= 23 && !askedBackupRead && act.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            askedBackupRead = true;
            act.requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}, Main.REQ_BACKUP_R);
            return;
        }
        backupRestore0();
    }

    void backupRestore0() {
        if (act.isFinishing()) return;
        act.toast("Buscando copias…");
        new Thread(new Runnable() { public void run() {
            final List<Backup.Info> found = Backup.find(act);
            act.h.post(new Runnable() { public void run() { showBackups(found); } });
        }}).start();
    }

    void showBackups(final List<Backup.Info> found) {
        if (act.isFinishing()) return;
        final Intent doc = backupDocIntent(false);
        if (found.isEmpty() && doc == null) {
            new TB(act, Main.dlg())
                .setTitle("No se encontró ninguna copia")
                .setMessage("No hay copias de iGARAGE en la memoria de la pantalla ni en las USB conectadas. El archivo se llama «iGARAGE-backup» y termina en .json.")
                .setPositiveButton("OK", null).show();
            return;
        }
        List<String> items = new ArrayList<String>();
        java.text.DateFormat df = I18n.sdf("d MMM yyyy, HH:mm");
        for (Backup.Info i : found) {
            items.add(df.format(new Date(i.created)) + "  ·  iGARAGE " + i.version
                + (Backup.AUTO.equals(i.file.getName()) ? "  ·  " + I18n.t("automática") : "") + "\n" + i.file.getParent());
        }
        if (doc != null) items.add(I18n.t("Buscar el archivo…"));
        new TB(act, Main.dlg()).raw().wide()
            .setTitle(I18n.t(found.isEmpty() ? "No se encontró ninguna copia" : "Elige la copia"))
            .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w >= found.size()) {
                    try { act.startActivityForResult(doc, Main.REQ_BACKUP_OPEN); } catch (Throwable e) { act.toast("No se pudo abrir el selector de archivos"); }
                    return;
                }
                try { confirmRestore(new String(Backup.readAll(new java.io.FileInputStream(found.get(w).file)), "UTF-8")); }
                catch (Throwable e) { act.toast("No se pudo leer el archivo"); }
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    void confirmRestore(final String json) {
        Backup.Info i = json == null ? null : Backup.peek(json);
        if (i == null) {
            new TB(act, Main.dlg()).setTitle("No se pudo restaurar")
                .setMessage("Este archivo no es una copia de seguridad de iGARAGE").setPositiveButton("OK", null).show();
            return;
        }
        String when = i.created > 0 ? I18n.sdf("d MMM yyyy, HH:mm").format(new Date(i.created)) : "—";
        String msg = I18n.t("Copia del") + " " + when + "  ·  iGARAGE " + i.version
            + (i.device.length() > 0 ? "\n" + I18n.t("Pantalla:") + " " + i.device : "")
            + "\n" + I18n.t("Ajustes guardados:") + " " + i.settings + (i.photo ? "  ·  " + I18n.t("con la foto del vehículo") : "")
            + "\n\n" + I18n.t("Se reemplaza toda la configuración actual de iGARAGE por la de la copia.");
        new TB(act, Main.dlg()).raw()
            .setTitle(I18n.t("¿Restaurar esta copia?"))
            .setMessage(msg)
            .setPositiveButton(I18n.t("Restaurar"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                String err = Backup.apply(act, json);
                if (err != null) {
                    new TB(act, Main.dlg()).setTitle("No se pudo restaurar").setMessage(err).setPositiveButton("OK", null).show();
                    return;
                }
                reloadAll();
                act.toast("Copia restaurada");
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    /** Después de restaurar: idioma, tema, color, odómetro y pantalla se vuelven a armar con lo restaurado. */
    void reloadAll() {
        I18n.init(act, act.prefs);
        LiveMapView.headingUp = act.prefs.getBoolean("map_heading", false);
        LiveMapView.carLow = act.prefs.getInt("map_car_pos", 0) == 1;
        act.applyThemeNow();
        act.applyAccent();
        try { act.lm.removeUpdates(act.odoListener); } catch (Throwable ignored) { Guard.soft(ignored); }
        act.odoRunning = false;
        act.aceite.startOdo();
        act.weatherAt = 0;
        act.rebuild();
        act.maybeWeather();
    }

    /** Copia automática: se actualiza poco después de cada cambio (y cada media hora si solo avanzó el kilometraje). */
    long backupDue;
}
