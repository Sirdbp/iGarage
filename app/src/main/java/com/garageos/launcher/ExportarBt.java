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
final class ExportarBt {
    final Main act;

    ExportarBt(Main act) { this.act = act; }


    void btExport() {
        // Android 6 a 9: permiso para escribir en la memoria (en Android 10+ se usa el selector de archivos)
        if (Main.SDK >= 23 && Main.SDK <= 28 && act.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            act.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, Main.REQ_BTEXP_W);
            return;
        }
        btExport0();
    }

    /** Elegir qué apps: todas las de fábrica parecidas (recomendado) o una sola. */
    void btExport0() {
        if (act.isFinishing()) return;
        ComponentName g = act.btMusicApp();
        final List<BtExport.App> apps = BtExport.candidates(act, act.clwBt ? BtBridge.PKG : g != null ? g.getPackageName() : null);
        if (apps.isEmpty()) { act.toast("No se encontraron apps de Bluetooth de fábrica"); return; }
        long total = 0;
        for (BtExport.App a : apps) total += a.size;
        String[] items = new String[apps.size() + 1];
        items[0] = I18n.t("Todas las de Bluetooth y música de fábrica (recomendado)") + "\n" + apps.size() + " apps · " + mb(total);
        for (int i = 0; i < apps.size(); i++) {
            BtExport.App a = apps.get(i);
            items[i + 1] = a.label + (a.guessed ? "  ★ " + I18n.t("detectada") : "") + "\n" + a.pkg + " · " + mb(a.size);
        }
        new TB(act, Main.dlg()).raw().wide()
            .setTitle(I18n.t("¿Qué app exportar?"))
            .setItems(items, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                btExportWhere(w == 0 ? apps : java.util.Collections.singletonList(apps.get(w - 1)));
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    static String mb(long b) {
        return b >= 1024 * 1024 ? String.format(I18n.num, "%.1f MB", b / 1048576f) : Math.max(1, b / 1024) + " KB";
    }

    /** Elegir dónde: la memoria de la pantalla o una USB conectada. */
    void btExportWhere(final List<BtExport.App> apps) {
        final List<File> roots = new ArrayList<File>();
        final List<String> items = new ArrayList<String>();
        roots.add(Backup.primary());
        items.add(I18n.t("Memoria de la pantalla") + "\n" + new File(Backup.primary(), "GarageDiag").getAbsolutePath());
        for (File u : Backup.removable(act)) {
            roots.add(u);
            items.add(I18n.t("Memoria USB") + "  ·  " + u.getName() + "\n" + new File(u, "GarageDiag").getAbsolutePath());
        }
        // selector de archivos de Android (4.4+); en Android 10+ es el único camino a una carpeta a la vista sin permisos
        Intent doc = null;
        if (Main.SDK >= 19) {
            doc = new Intent("android.intent.action.CREATE_DOCUMENT");
            doc.addCategory(Intent.CATEGORY_OPENABLE);
            doc.setType("application/zip");
            doc.putExtra(Intent.EXTRA_TITLE, BtExport.zipName());
            try { if (act.getPackageManager().resolveActivity(doc, 0) == null) doc = null; } catch (Throwable e) { doc = null; }
        }
        final Intent fdoc = doc;
        if (fdoc != null && Main.SDK >= 29) { btExportPick(apps, fdoc); return; }
        if (fdoc != null) items.add(I18n.t("Elegir otra carpeta…"));
        if (items.size() == 1) { btExportRun(apps, roots.get(0)); return; }
        new TB(act, Main.dlg()).raw().wide()
            .setTitle(I18n.t("¿Dónde guardar el archivo?"))
            .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w < roots.size()) btExportRun(apps, roots.get(w));
                else btExportPick(apps, fdoc);
            }})
            .setNegativeButton(I18n.t("Cancelar"), null)
            .show();
    }

    void btExportPick(List<BtExport.App> apps, Intent doc) {
        act.btExportPending = apps;
        try { act.startActivityForResult(doc, Main.REQ_BTEXP_CREATE); }
        catch (Throwable e) { btExportRun(apps, Backup.primary()); }   // sin selector: a la memoria de la pantalla
    }

    /** El archivo elegido en el selector de Android. */
    void btExportDocument(final Uri uri) {
        final List<BtExport.App> apps = act.btExportPending;
        act.btExportPending = null;
        if (apps == null) return;
        act.toast("Exportando… puede tardar un minuto");
        new Thread(new Runnable() { public void run() {
            BtExport.Result r;
            try { r = BtExport.writeZip(act, apps, act.getContentResolver().openOutputStream(uri)); }
            catch (Throwable e) { r = new BtExport.Result(); r.error = String.valueOf(e); }
            final BtExport.Result fr = r;
            String name = uri.getLastPathSegment();
            final String where = name != null ? name : uri.toString();
            act.h.post(new Runnable() { public void run() { btExportDone(fr, where, fr.error == null ? fr.bytes : -1); } });
        }}).start();
    }

    void btExportRun(final List<BtExport.App> apps, final File root) {
        act.toast("Exportando… puede tardar un minuto");
        new Thread(new Runnable() { public void run() {
            final BtExport.Result r = BtExport.export(act, apps, root);
            act.h.post(new Runnable() { public void run() {
                btExportDone(r, r.zip != null ? r.zip.getAbsolutePath() : null, r.zip != null ? r.zip.length() : -1);
            }});
        }}).start();
    }

    void btExportDone(BtExport.Result r, String where, long size) {
        if (act.isFinishing()) return;
        if (r.error != null || where == null) {
            new TB(act, Main.dlg()).raw().setTitle(I18n.t("No se pudo exportar"))
                .setMessage(I18n.t("No se pudo guardar el archivo") + "\n\n" + r.error).setPositiveButton("OK", null).show();
            return;
        }
        String msg = I18n.t("Se guardó en:") + "\n" + where + "\n" + r.apps + " apps · " + mb(size) + "\n\n"
            + I18n.t("Adjunta ese archivo .zip en tu reporte de GitHub (o en el mensaje donde te lo pidieron). Si pesa más de 25 MB, súbelo a Google Drive y comparte el enlace.");
        new TB(act, Main.dlg()).raw().setTitle(I18n.t("Exportación lista")).setMessage(msg).setPositiveButton("OK", null).show();
    }

    /** «Mostrar sobre otras apps» para abrirse solo al encender (Android 10+, versión de GitHub). */
    void askOverlay() {
        new TB(act, Main.dlg()).setTitle("Abrir iGARAGE al encender")
            .setMessage("Desde Android 10, una app solo puede abrirse sola al encender si tiene el permiso «Mostrar sobre otras apps». iGARAGE lo usa únicamente para eso.\n\nEn la ventana que se abre, busca iGARAGE y actívalo.")
            .setPositiveButton("Abrir el ajuste", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                try {
                    act.startActivity(new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION", Uri.parse("package:" + act.getPackageName()))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Throwable e) {
                    try { act.startActivity(new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                    catch (Throwable e2) { act.toast("Esta pantalla no tiene ese ajuste"); }
                }
            }})
            .setNegativeButton("Ahora no", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { act.showSettings(act.settingsCat); } })
            .show();
    }

    /** La vuelta a iGARAGE usa el servicio de Accesibilidad de iGARAGE (el mismo de la carátula de Open Headunit). */
    void askGuardAccess() {
        new TB(act, Main.dlg()).setTitle("Volver a iGARAGE al tocar Inicio")
            .setMessage("Algunas pantallas abren su menú de fábrica al encender o al tocar Inicio aunque iGARAGE sea el launcher. Con esto, iGARAGE vuelve solo cuando aparece ese menú.\n\nPara verlo, Android pide activar la Accesibilidad de iGARAGE («Carátula de Android Auto»). No lee lo que escribes ni guarda ni envía nada. Para entrar al menú de fábrica: Ajustes → Sistema → Abrir el launcher de fábrica.")
            .setPositiveButton("Abrir Accesibilidad", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { openAccessibility(); } })
            .setNegativeButton("Ahora no", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { act.showSettings(act.settingsCat); } })
            .show();
    }

    void openAccessibility() {
        try {
            act.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            act.toast("Activa «Carátula de Android Auto» (iGARAGE)");
        } catch (Throwable e) {
            act.toast("No se pudo abrir Accesibilidad");
        }
    }

    long currentPos() {
        long p = act.posBaseMs;
        if (act.playingState != null && act.playingState) p += SystemClock.elapsedRealtime() - act.posBaseAt;
        if (act.durMs > 0 && p > act.durMs) p = act.durMs;
        return p;
    }

    static String fmt(long ms) {
        long sec = Math.max(0, ms / 1000);
        return (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
    }

    void renderTrack() {
        if (act.trackTv == null) return;
        if (act.curTitle == null && act.curArtist == null) {
            act.notifHint = act.carbonoUi.wantsNotifAccess();
            act.trackTv.setText(I18n.t(act.notifHint ? "Música sonando" : "Nada sonando"));
            act.artistTv.setText(I18n.t(act.notifHint ? "Toca para ver la canción" : "Radio, Bluetooth o USB"));
            act.sourceTv.setText("");
            act.timePosTv.setText("");
            act.playerArt.setArt(null);
            act.playerArt.setProgress(-1);
            if (act.faroBar != null) act.faroBar.set(-1);
            if (act.cdPosTv != null) { act.cdPosTv.setText(""); act.cdDurTv.setText(""); }
        } else {
            boolean aaOff = act.curSource != null && act.curSource.toLowerCase(Main.ES).contains("headunit")
                    && ("Conectado".equalsIgnoreCase(act.curArtist) || "Connected".equalsIgnoreCase(act.curArtist));
            act.trackTv.setText(act.curTitle != null ? act.curTitle : (act.curSource != null ? I18n.t(act.curSource) : ""));
            act.artistTv.setText(aaOff ? I18n.t("Activa «Pista actual de AA» en Open Headunit") : (act.curArtist != null ? act.curArtist : ""));
            act.sourceTv.setText(act.curSource != null ? I18n.t(act.curSource).toUpperCase(I18n.loc) : "");
            act.playerArt.setArt(act.curArt != null || aaOff ? act.curArt : onlineCover());
            updateProgress();
        }
        if (act.playIc != null) {
            boolean on = act.playingState != null ? act.playingState
                    : ((AudioManager) act.getSystemService(act.AUDIO_SERVICE)).isMusicActive();
            act.playIc.setImageBitmap(act.asset(on ? "ic/pause.png" : "ic/play_arrow.png"));
            if (act.ckDot != null) act.ckDot.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
    }

    /**
     * Carátula de internet (Ajustes → Música) para la canción que llegó sin ella. Se espera 3 s: la notificación de
     * Open Headunit o la app pueden mandar la suya un instante después, y esa siempre manda.
     */
    Bitmap onlineCover() {
        if (act.curTitle == null || act.curArtist == null || !act.prefs.getBoolean("cover_online", false)) return null;
        if (act.curSource != null && act.curSource.toLowerCase(Main.ES).contains("radio")) return null;   // nombre de la emisora, no una canción
        final String k = CoverFetch.key(act.curArtist, act.curTitle);
        if (k.equals(act.coverKey)) return act.coverArt;
        if (k.equals(act.coverAsked)) return null;
        act.coverAsked = k;
        act.h.postDelayed(new Runnable() { public void run() {
            if (act.curArt != null || act.curTitle == null || act.curArtist == null || !k.equals(CoverFetch.key(act.curArtist, act.curTitle))) return;
            CoverFetch.fetch(act, act.curArtist, act.curTitle, new CoverFetch.Listener() {
                public void onCover(final String key, final Bitmap art) {
                    if (art == null) return;
                    act.h.post(new Runnable() { public void run() {
                        // queda con su canción: solo se muestra mientras suene esa y la fuente no traiga carátula
                        act.coverKey = key;
                        act.coverArt = art;
                        renderTrack();
                    }});
                }
            });
        }}, 3000);
        return null;
    }

    /**
     * 2.36: prueba de la carátula por internet, paso a paso (MusicBrainz, Cover Art Archive, iTunes y sus imágenes),
     * con la canción que suena. También queda en GarageDiag/caratulas.txt para pedírsela a quien no le funcione.
     */
    void testCovers() {
        act.toast("Probando…");
        final String ar = act.curArtist, ti = act.curTitle;
        final String head = "Fuente: " + (act.curSource != null ? act.curSource : "—") + "\nPista: " + (ti != null ? ti : "—") + " — " + (ar != null ? ar : "—")
                + "\nCarátula de la fuente: " + (act.curArt != null ? act.curArt.getWidth() + "x" + act.curArt.getHeight() + " (con ella no se busca)" : "no")
                + "\nÚltima búsqueda: " + CoverFetch.lastInfo + "\n\n";
        new Thread(new Runnable() { public void run() {
            final String r = head + CoverFetch.test(act, ar, ti);
            try {
                java.io.File d = new java.io.File(Canal.PLAY ? Store.root() : android.os.Environment.getExternalStorageDirectory(), "GarageDiag");
                d.mkdirs();
                java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(d, "caratulas.txt"));
                o.write(r.getBytes("UTF-8"));
                o.close();
            } catch (Throwable ignored) { Guard.soft(ignored); }
            act.h.post(new Runnable() { public void run() {
                if (act.isFinishing()) return;
                new TB(act, Main.dlg()).diag().setTitle("Prueba de carátulas")
                    .setMessage(r + "\n" + I18n.t("Se guarda en GarageDiag/caratulas.txt")).setPositiveButton("OK", null).show();
            }});
        }}).start();
    }

    void updateProgress() {
        act.cardsUi.updateCardsVol();
        if (act.cdPosTv != null) {
            boolean has = act.playerArt != null && (act.curTitle != null || act.curArtist != null) && act.durMs > 0;
            act.cdPosTv.setText(has && act.posKnown ? fmt(currentPos()) : "");
            act.cdDurTv.setText(has ? fmt(act.durMs) : "");
        }
        if (act.playerArt == null || (act.curTitle == null && act.curArtist == null)) return;
        if (act.durMs > 0 && act.posKnown) {
            long p = currentPos();
            act.playerArt.setProgress(p / (float) act.durMs);
            act.timePosTv.setText(fmt(p) + "  /  " + fmt(act.durMs));
            if (act.faroBar != null) act.faroBar.set(p / (float) act.durMs);
        } else if (act.durMs > 0) {
            act.playerArt.setProgress(-1);
            act.timePosTv.setText(fmt(act.durMs));
            if (act.faroBar != null) act.faroBar.set(-1);
        } else {
            act.playerArt.setProgress(-1);
            act.timePosTv.setText("");
            if (act.faroBar != null) act.faroBar.set(-1);
        }
    }
}
