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
final class BarraInferior {
    final Main act;

    BarraInferior(Main act) { this.act = act; }


    // ───────────────────────── barra inferior personalizable ─────────────────────────
    // Cada botón guarda en "dock_N" una app ("app:paquete/Actividad") o una función ("fn:id"), y en "dock_N_name"
    // un nombre propio opcional. Sin nada guardado, cada botón hace lo de siempre (DOCK_DEFAULT).

    static final String[] DOCK_DEFAULT = {"radio", "bt", "cam", "web", "files", "settings", "apps"};

    /** Función de fábrica del botón i según la cantidad de botones: «Apps» siempre al final (2.19). Con 7, lo de siempre. */
    String dockDefault(int i) {
        if (i == act.dockCount - 1) return "apps";
        if (i < 6) return DOCK_DEFAULT[i];
        String[] extra = {"music", "nav", "aa"};
        return extra[Math.min(extra.length - 1, i - 6)];
    }

    String[] dockFn(String id) {
        for (String[] f : Main.DOCK_FNS) if (f[0].equals(id)) return f;
        return Main.DOCK_FNS[Main.DOCK_FNS.length - 1];
    }

    /** Lo que hace el botón N: "app:…" o "fn:…". Si la app elegida ya no está instalada, vuelve a lo de siempre. */
    String dockTarget(int i) {
        String t = act.prefs.getString("dock_" + i, null);
        if (t != null && t.startsWith("app:")) {
            ComponentName cn = ComponentName.unflattenFromString(t.substring(4));
            if (cn != null && act.installed(cn.getPackageName())) return t;
            t = null;
        }
        return t != null ? t : "fn:" + dockDefault(i);
    }

    String dockName(int i) {
        String custom = act.prefs.getString("dock_" + i + "_name", "").trim();
        if (custom.length() > 0) return custom;
        String t = dockTarget(i);
        if (t.startsWith("app:")) return act.labelOf(t.substring(4));
        String id = t.substring(3);
        return "web".equals(id) ? "Navegador" : dockFn(id)[1];
    }

    /** Pack de íconos elegido (2.19); null = íconos de siempre. */
    IconPack iconPack() {
        String p = act.prefs.getString("icon_pack", "");
        if (p.length() == 0) return null;
        IconPack ip = IconPack.get(act, p);
        if (ip == null && !act.installed(p)) act.prefs.edit().remove("icon_pack").apply();
        return ip;
    }

    /** Ícono propio de la app para el tema que se ve (cajón → dejar presionada → «Editar ícono»); null = no tiene. */
    Drawable customIcon(String key) {
        try {
            Bitmap b = AppIcons.get(act, key, Main.LIGHT);
            return b != null ? new android.graphics.drawable.BitmapDrawable(act.getResources(), b) : null;
        } catch (Throwable e) { return null; }
    }

    /** Ícono de una app de la lista: el propio si tiene, si no el del pack si lo trae, si no el de siempre. */
    Drawable iconOf(ResolveInfo r) {
        Drawable own = customIcon(AppIcons.key(r.activityInfo.packageName, r.activityInfo.name));
        if (own != null) return own;
        return stockIcon(r);
    }

    /** Ícono sin el propio: el del pack o el de siempre. */
    Drawable stockIcon(ResolveInfo r) {
        try {
            IconPack ip = iconPack();
            if (ip != null) {
                Drawable d = ip.icon(new ComponentName(r.activityInfo.packageName, r.activityInfo.name));
                if (d != null) return d;
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            return r.loadIcon(act.getPackageManager());
        } catch (OutOfMemoryError e) {
            // 2.31: pantallas con poca memoria y muchas apps (la regresión lo vio en Android 4.1): un ícono genérico
            // en vez de cerrar iGARAGE
            System.gc();
            try { return act.getResources().getDrawable(android.R.drawable.sym_def_app_icon); } catch (Throwable t) { return null; }
        }
    }

    /**
     * Con «Íconos de las apps» (2.19, Reinaldo, Lucas Cacciola): la app que abre cada función (radio, Bluetooth,
     * cámara, archivos, navegación, música) con su propio ícono. null = se queda el ícono redondo de iGARAGE.
     */
    Drawable fnAppIcon(String id) {
        try {
            String saved = null;
            int slot = -1;
            if ("radio".equals(id)) slot = 0;
            else if ("bt".equals(id)) slot = 1;
            else if ("cam".equals(id)) slot = 2;
            else if ("files".equals(id)) slot = 3;
            else if ("nav".equals(id)) { saved = act.prefs.getString("nav_app", null); if ("internal".equals(saved)) saved = null; }
            else if ("music".equals(id)) saved = act.prefs.getString("music_app", null);
            else return null;
            if (slot >= 0) {
                saved = act.prefs.getString(Main.SLOTS[slot][0], null);
                if (saved == null) {
                    ResolveInfo r = act.find(Main.SLOTS[slot][2], Main.SLOTS[slot][3]);
                    return r != null ? iconOf(r) : null;
                }
            }
            return saved != null ? appIcon(saved) : null;
        } catch (Throwable e) { return null; }
    }

    Drawable appIcon(String component) {
        Drawable own = customIcon(AppIcons.key(component));
        if (own != null) return own;
        try {
            IconPack ip = iconPack();
            if (ip != null) {
                Drawable d = ip.icon(ComponentName.unflattenFromString(component));
                if (d != null) return d;
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
        try {
            return act.getPackageManager().getActivityIcon(ComponentName.unflattenFromString(component));
        } catch (Throwable e) {
            try { return act.getPackageManager().getApplicationIcon(ComponentName.unflattenFromString(component).getPackageName()); }
            catch (Throwable e2) { return null; }
        }
    }

    void buildDock() {
        // tamaños según la barra: normal (como siempre), compacta (menos alta) o lateral (botones al costado)
        // 2.19: cantidad de botones (4 a 10) y tamaño de los íconos (Tinoyevski #18, MIGSGx #12). 7 y normal = lo de siempre.
        final int n = act.dockCount;
        int isz = act.prefs.getInt("dock_icon_size", 1);
        // 2.36 (#74, shaharyarz): «Muy grande» (3) y «Enorme» (4). Con ellos los nombres también crecen y, en la barra
        // lateral, los botones se juntan en el centro en vez de repartirse a lo alto. Pequeño/Normal/Grande, como siempre.
        boolean big = isz >= 3;
        float ik = isz == 0 ? 0.82f : isz == 2 ? 1.2f : isz == 3 ? 1.5f : isz >= 4 ? 1.8f : 1f;
        float lk = isz == 3 ? 1.2f : isz >= 4 ? 1.35f : 1f;
        final float lblSize = (act.sideDock ? 10 : act.compactDock ? 12 : 13) * lk, lblPad = act.sideDock ? 2 : act.compactDock ? 2 : 8;
        final float lblH = act.dockLabels ? lblSize * Main.FONT * 1.3f + lblPad : 0;
        final float railX = act.railLeft ? 16 : 1016 + act.ex, step0 = (act.boardH - 24) / (float) n;
        float cs0 = (act.sideDock ? (act.dockLabels ? 40 : 48) : act.compactDock ? 50 : 64) * ik;
        if (act.sideDock) cs0 = Math.min(cs0, step0 - (act.dockLabels ? 18 : 6));          // que quepan en la barra lateral
        if (act.sideDock && big) cs0 = Math.min(cs0, Math.min(Main.RAIL - 10, step0 - lblH - 6));
        if (big && !act.sideDock) {   // que el círculo y el nombre quepan en su franja
            float hAvail = act.compactDock ? act.boardH - act.dockTop - 8 : act.dockLabels ? 110 : 132;
            cs0 = Math.min(cs0, hAvail - lblH - 4);
        }
        // barra lateral agrupada (solo con los tamaños nuevos): cada botón ocupa lo justo y el grupo queda centrado
        final float step = act.sideDock && big ? Math.min(step0, cs0 + lblH + 16) : step0;
        final float railY0 = 12 + ((act.boardH - 24) - step * n) / 2;
        final boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
        // botones a lo ancho: con 7 se usan las posiciones de siempre; con otra cantidad se reparten parejo
        final float slotW = n == 7 && !act.vertical ? 138 + act.ex / 6 : (948 + act.ex) / (float) n, itemW = Math.min(120, slotW - 4);
        final float x0 = n == 7 && !act.vertical ? 38 : 38 + (slotW - itemW) / 2;
        if (act.vertical || big) cs0 = Math.min(cs0, (big ? itemW : slotW) - 10);     // con muchos botones, que no se monten
        final float cs = cs0;          // círculo
        if (act.sideDock) {
            View rail = new View(act);
            rail.setBackground(act.round(Main.DOCK, 20));
            act.place(act.board, rail, railX, 12, Main.RAIL, act.boardH - 24);
        }
        for (int i = 0; i < n; i++) {
            final int idx = i;
            String t = dockTarget(i);
            LinearLayout b = new LinearLayout(act);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER_HORIZONTAL);
            Drawable appIc = t.startsWith("app:") ? appIcon(t.substring(4)) : appStyle ? fnAppIcon(t.substring(3)) : null;
            if (appIc != null) {
                FrameLayout f = new FrameLayout(act);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(Main.CIRCLE);
                f.setBackground(g);
                ImageView iv = new ImageView(act);
                iv.setImageDrawable(appIc);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (cs * 0.69f * act.s), (int) (cs * 0.69f * act.s));
                lp.gravity = Gravity.CENTER;
                f.addView(iv, lp);
                b.addView(f, new LinearLayout.LayoutParams((int) (cs * act.s), (int) (cs * act.s)));
            } else {
                String id = t.startsWith("fn:") ? t.substring(3) : dockDefault(i);
                b.addView(act.circleIcon(dockFn(id)[2], cs, cs * 0.44f, Main.CIRCLE), new LinearLayout.LayoutParams((int) (cs * act.s), (int) (cs * act.s)));
            }
            if (act.dockLabels) {
                TextView l = act.tv(dockName(i), lblSize, Main.SOFT, false);
                l.setGravity(Gravity.CENTER_HORIZONTAL);
                l.setSingleLine(true);
                l.setEllipsize(android.text.TextUtils.TruncateAt.END);
                l.setPadding(0, (int) (lblPad * act.s), 0, 0);
                b.addView(l, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                b.setGravity(Gravity.CENTER);   // sin nombres: el círculo queda centrado en la franja
            }
            if (act.sideDock) { b.setGravity(Gravity.CENTER); act.place(act.board, b, railX, railY0 + step * i, Main.RAIL, step); }
            else if (act.compactDock) { b.setGravity(Gravity.CENTER); act.place(act.board, b, x0 + slotW * i, act.dockTop + 4, itemW, act.boardH - act.dockTop - 8); }
            else act.place(act.board, b, x0 + slotW * i, act.dockTop + (act.dockLabels ? 18 : 6), itemW, act.dockLabels ? 110 : 132);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { act.carbonoUi.runDock(idx); }
            });
            b.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { act.carbonoUi.dockMenu(idx, null); return true; }
            });
        }
    }
}
