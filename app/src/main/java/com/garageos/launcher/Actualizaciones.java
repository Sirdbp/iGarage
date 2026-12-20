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
final class Actualizaciones {
    final Main act;

    Actualizaciones(Main act) { this.act = act; }


    // ───────────────────────── actualizaciones, estrella y donaciones ─────────────────────────

    private boolean updBusy, promptShown;

    /** Al volver al inicio: busca versión nueva (1 vez al día) o, si toca, el recuadro «¿Te gusta iGARAGE?». */
    void autoChecks() {
        if (act.welcome != null) { act.h.postDelayed(new Runnable() { public void run() { autoChecks(); } }, act.welcome.remaining() + 800); return; }
        if (!act.hasWindowFocus() || act.settingsView != null || act.drawer != null) return;
        if (!act.homeAsked && act.prefs.getBoolean("setup_done", false) && !act.prefs.getBoolean("home_never", false) && act.inicioPred.askDefaultHome(null)) return;
        if (act.aceite.oilAlert()) return;
        if (act.mant.maintAlert()) return;
        long now = System.currentTimeMillis();
        boolean auto = act.prefs.getBoolean("auto_update", !Updates.fromFdroid(act));
        if (act.getPackageName().endsWith(".debug")) auto = false;   // la versión de prueba no ofrece actualizar a la normal
        if (Canal.PLAY) auto = false;                            // en Play actualiza la tienda
        if (auto && now - act.prefs.getLong("upd_last", 0) > 20L * 3600 * 1000) { checkUpdates(false); return; }
        int opens = act.prefs.getInt("opens", 0) + 1;
        long first = act.prefs.getLong("first_use", 0);
        SharedPreferences.Editor e = act.prefs.edit().putInt("opens", opens);
        if (first == 0) e.putLong("first_use", first = now);
        e.apply();
    }

    void checkUpdates(final boolean manual) {
        if (updBusy) return;
        updBusy = true;
        if (manual) act.toast("Buscando actualizaciones…");
        Updates.check(act, new Updates.Listener() {
            public void onResult(final Updates.Release r, final String err) {
                act.h.post(new Runnable() { public void run() {
                    updBusy = false;
                    if (act.settingsView != null && act.settingsCat == Main.C_ABOUT) act.showSettings(Main.C_ABOUT);
                    if (r != null) {
                        if (manual || !r.version.equals(act.prefs.getString("upd_skip", ""))) updateDialog(r);
                    } else if (manual) {
                        if (err != null) linkDialog("No se pudo comprobar", "Esta pantalla no logró conectarse con GitHub (" + shortNetErr(err) + "). Puedes revisar las versiones desde tu celular:", Updates.RELEASES_URL);
                        else new TB(act, Main.dlg()).setTitle("Tienes la última versión (" + Updates.currentVersion(act) + ")")
                            .setMessage("Fuentes consultadas:\n" + Updates.lastReport).setPositiveButton("OK", null).show();
                    }
                }});
            }
        });
    }

    static String shortNetErr(String e) {
        if (e.contains("SSL") || e.contains("handshake")) return "cifrado no compatible";
        if (e.contains("UnknownHost")) return "sin internet";
        if (e.contains("Timeout")) return "tiempo agotado";
        return "error de red";
    }

    void updateDialog(final Updates.Release r) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * act.s);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView v = act.tv("Tienes la " + Updates.currentVersion(act) + " · nueva: " + r.version, 13, Main.MUTED, false);
        box.addView(v);
        // 2.41: aviso contra páginas falsas antes de las notas (se retira con «[](#sin-aviso)» en las notas; ver Updates)
        if (Updates.scamNotice(r.notes)) box.addView(scamCard());
        android.widget.ScrollView sc = new android.widget.ScrollView(act);
        // las notas vienen en español y en inglés (y a veces en más idiomas): se muestra la del idioma elegido
        String nt = Updates.plain(Updates.localNotes(r.notes));
        TextView notes = act.tv("Mejoras y correcciones.", 14, Main.TEXT, false);
        if (nt.length() > 0) notes.setText(nt);
        notes.setSingleLine(false);
        notes.setPadding(0, (int) (10 * act.s), 0, (int) (10 * act.s));
        sc.addView(notes);
        // con el aviso contra estafas las notas quedan un poco más bajas, para que la ventana quepa en 600 px
        box.addView(sc, new LinearLayout.LayoutParams(-1, (int) ((Updates.scamNotice(r.notes) ? 150 : 200) * act.s)));
        AlertDialog.Builder b = new TB(act, Main.dlg())
            .setTitle("Nueva versión de iGARAGE")
            .setView(box);
        if (Updates.fromFdroid(act) && !act.prefs.getBoolean("auto_update", false)) {
            // instalada desde una tienda: se actualiza por ahí; GitHub queda como opción explícita
            v.setText(I18n.t("Tienes la " + Updates.currentVersion(act) + " · en GitHub: " + r.version
                + "\nActualiza desde " + Updates.storeName(act) + " cuando llegue. Descargar de GitHub omite la revisión de la tienda."));
            b.setPositiveButton("Entendido", null)
             .setNeutralButton("Ver en GitHub", new DialogInterface.OnClickListener() {
                 public void onClick(DialogInterface d, int w) { linkDialog("iGARAGE " + r.version, "Descarga desde GitHub:", r.pageUrl); } })
             .show();
            return;
        }
        b
            .setPositiveButton(r.apkUrl != null ? "Descargar e instalar" : "Ver en GitHub", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (r.apkUrl != null) downloadUpdate(r); else linkDialog("iGARAGE " + r.version, "Descarga la nueva versión desde:", r.pageUrl);
                }
            })
            .setNeutralButton("Omitir esta versión", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { act.prefs.edit().putString("upd_skip", r.version).apply(); }
            })
            .setNegativeButton("Más tarde", null);
        b.show();
    }

    /**
     * 2.41: tarjeta de aviso contra estafas (garageos.com y páginas parecidas no son de iGARAGE). Va en la ventana de
     * «Nueva versión», antes de las notas. Los textos pasan por I18n como todos, así que entran en cada idioma nuevo.
     */
    View scamCard() {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (12 * act.s);
        card.setPadding(p, (int) (10 * act.s), p, (int) (10 * act.s));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(12 * act.s);
        bg.setColor((Main.RED & 0x00FFFFFF) | 0x22000000);
        bg.setStroke(Math.max(1, (int) (1.5f * act.s)), (Main.RED & 0x00FFFFFF) | 0x99000000);
        card.setBackgroundDrawable(bg);
        TextView t = act.tv("Cuidado con las estafas", 14, Main.RED, true);
        card.addView(t);
        TextView m = act.tv("iGARAGE es gratis y no se vende. garageos.com y páginas parecidas no son nuestras: no pagues ni descargues nada de ahí. Las únicas fuentes oficiales son:", 13, Main.TEXT, false);
        m.setSingleLine(false);
        m.setPadding(0, (int) (4 * act.s), 0, 0);
        card.addView(m);
        TextView links = act.tv(Updates.REPO_URL.replace("https://", "") + "\n" + Updates.SITE_URL.replace("https://", "").replaceAll("/$", ""), 13, Main.TEXT, true);
        links.setSingleLine(false);
        links.setPadding(0, (int) (4 * act.s), 0, 0);
        card.addView(links);
        TextView f = act.tv("Si algún día hay una página nueva, lo anunciaremos aquí y donde siempre hemos promocionado iGARAGE.", 12, Main.MUTED, false);
        f.setSingleLine(false);
        f.setPadding(0, (int) (4 * act.s), 0, 0);
        card.addView(f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (10 * act.s);
        card.setLayoutParams(lp);
        return card;
    }

    /** Descarga el APK y abre el instalador; si esta pantalla no puede conectarse, muestra el código QR. */
    void downloadUpdate(final Updates.Release r) {
        if (Canal.PLAY || !act.inicioPred.unknownSourcesOk()) return;   // en Play actualiza la tienda
        final Main.ProgressDialogLite pd = act.new ProgressDialogLite("Descargando iGARAGE " + r.version + "…");
        new Thread(new Runnable() { public void run() {
            File out = null;
            try {
                if (r.apkUrl == null || !r.apkUrl.startsWith(Updates.APK_PREFIX)) throw new Exception("origen no permitido");
                byte[] data = Net.get(r.apkUrl, 60000);
                File dir = act.getExternalFilesDir(null);
                if (dir == null) dir = act.getFilesDir();
                dir.mkdirs();
                out = new File(dir, "iGARAGE-" + r.version + ".apk");
                java.io.FileOutputStream os = new java.io.FileOutputStream(out);
                os.write(data);
                os.close();
                out.setReadable(true, false);
                if (!act.inicioPred.verifyApk(out)) {
                    Guard.log("Actualización rechazada: el APK descargado no es iGARAGE firmado con la misma llave.");
                    out.delete();
                    out = null;
                }
            } catch (Throwable e) { out = null; }
            final File f = out;
            act.runOnUiThread(new Runnable() { public void run() {
                pd.dismiss();
                if (f != null) act.inicioPred.installFile(f, "iGARAGE " + r.version);
                else linkDialog("Descárgala desde tu celular", "Esta pantalla no pudo descargar el archivo. Escanea el código, descarga el APK y pásalo por USB.", r.pageUrl);
            }});
        }}).start();
    }

    void enjoyDialog() {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (22 * act.s);
        box.setPadding(pad, pad, pad, (int) (6 * act.s));
        ImageView logo = new ImageView(act);
        logo.setImageBitmap(act.asset("logo.png"));
        box.addView(logo, new LinearLayout.LayoutParams((int) (64 * act.s), (int) (64 * act.s)));
        TextView t = act.tv("¿Disfrutando iGARAGE?", 20, Main.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, (int) (14 * act.s), 0, (int) (8 * act.s));
        box.addView(t);
        TextView m = act.tv("Si te gusta usar iGARAGE, dale una estrella en GitHub.", 14, Main.SOFT, false);
        m.setSingleLine(false);
        m.setGravity(Gravity.CENTER);
        box.addView(m);
        TB enjoy = new TB(act, Main.dlg())
            .setView(box)
            .setPositiveButton("Dar una estrella", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    act.prefs.edit().putBoolean("enjoy_done", true).apply();
                    linkDialog("Dar una estrella ⭐", "Abre el repositorio y toca «Star». ¡Gracias!", Updates.REPO_URL);
                }
            });
        enjoy.setNegativeButton("Más tarde", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    act.prefs.edit().putLong("enjoy_next", System.currentTimeMillis() + 45L * 24 * 3600 * 1000).apply();
                }
            })
            .show();
    }

    /** Enlace con código QR: en pantallas viejas el navegador no abre GitHub, pero el celular sí. */
    void linkDialog(String title, String msg, final String url) {
        LinearLayout box = new LinearLayout(act);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int pad = (int) (20 * act.s);
        box.setPadding(pad, pad, pad, (int) (6 * act.s));
        ImageView qr = new ImageView(act);
        qr.setImageBitmap(qrBitmap(url, (int) (200 * act.s)));
        box.addView(qr, new LinearLayout.LayoutParams((int) (200 * act.s), (int) (200 * act.s)));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (20 * act.s), 0, 0, 0);
        TextView m = act.tv(msg, 14, Main.SOFT, false);
        m.setSingleLine(false);
        col.addView(m);
        TextView hint = act.tv("Escanéalo con la cámara de tu celular o entra a:", 12, Main.MUTED, false);
        hint.setSingleLine(false);
        hint.setPadding(0, (int) (12 * act.s), 0, (int) (4 * act.s));
        col.addView(hint);
        TextView link = act.tv(url.replace("https://", ""), 13, Main.RED, true);
        link.setSingleLine(false);
        col.addView(link);
        box.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        new TB(act, Main.dlg())
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Abrir aquí", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try { act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                    catch (Throwable e) { act.toast("No hay navegador disponible"); }
                }
            })
            .setNegativeButton("Cerrar", null)
            .show();
    }

    static Bitmap qrBitmap(String text, int size) {
        io.nayuki.qrcodegen.QrCode q = io.nayuki.qrcodegen.QrCode.encodeText(text, io.nayuki.qrcodegen.QrCode.Ecc.MEDIUM);
        int border = 2, n = q.size + border * 2;
        int scale = Math.max(1, size / n);
        Bitmap b = Bitmap.createBitmap(n * scale, n * scale, Bitmap.Config.RGB_565);
        b.eraseColor(Color.WHITE);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint();
        p.setColor(Color.BLACK);
        for (int y = 0; y < q.size; y++)
            for (int x = 0; x < q.size; x++)
                if (q.getModule(x, y)) c.drawRect((x + border) * scale, (y + border) * scale, (x + border + 1) * scale, (y + border + 1) * scale, p);
        return b;
    }
}
