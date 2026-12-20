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
final class Cajon {
    final Main act;

    Cajon(Main act) { this.act = act; }


    // (vive en InicioPredeterminado.java)

    // ───────────────────────── cajón de apps ─────────────────────────

    void openDrawer() {
        float keep = act.s;
        act.s = act.uiS;
        try { openDrawer0(); } finally { act.s = keep; }
    }

    void openDrawer0() {
        if (act.drawer != null) return;
        act.loadApps();
        act.drawer = new FrameLayout(act);
        act.drawer.setBackgroundColor((Main.BG & 0x00FFFFFF) | 0xF5000000);
        act.drawer.setClickable(true);

        TextView title = act.tv("Aplicaciones  ·  Android " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")", 18, Main.TEXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2);
        tlp.leftMargin = (int) (28 * act.s);
        tlp.topMargin = (int) (20 * act.s);
        act.drawer.addView(title, tlp);

        // Apps ocultas (issue #6): no se muestran aquí, pero siguen instaladas y se pueden elegir para los botones.
        final java.util.HashSet<String> hidden = hiddenApps();
        final List<ResolveInfo> shown = new ArrayList<ResolveInfo>();
        for (ResolveInfo r : act.apps) if (!hidden.contains(compKey(r))) shown.add(r);
        int nHidden = act.apps.size() - shown.size();
        act.sortApps(shown);

        LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final int oi = Math.max(0, java.util.Arrays.asList(Main.APP_ORDERS).indexOf(act.prefs.getString("apps_order", "az")));
        TextView ord = act.tv(I18n.t("Orden") + ": " + I18n.t(Main.APP_ORDER_NAMES[oi]), 15, Main.SOFT, false);
        ord.setGravity(Gravity.CENTER);
        ord.setBackground(act.round(Main.BTN, 18));
        ord.setPadding((int) (16 * act.s), (int) (8 * act.s), (int) (16 * act.s), (int) (8 * act.s));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, -2);
        olp.rightMargin = (int) (10 * act.s);
        bar.addView(ord, olp);
        ord.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String[] tr = new String[Main.APP_ORDER_NAMES.length];
                for (int i = 0; i < tr.length; i++) tr[i] = I18n.t(Main.APP_ORDER_NAMES[i]);
                new TB(act, Main.dlg()).raw()
                    .setTitle(I18n.t("Orden de las apps"))
                    .setSingleChoiceItems(tr, oi, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        if (w == 4 && act.manualOrder().isEmpty()) {
                            act.saveManual(shown);   // arranca del orden que se ve
                            act.toast("Deja presionada una app y elige «Mover» para cambiarla de lugar");
                        }
                        act.prefs.edit().putString("apps_order", Main.APP_ORDERS[w]).apply();
                        closeDrawer(); openDrawer();
                    }})
                    .show();
            }
        });
        if (nHidden > 0) {
            TextView hid = act.tv(I18n.t("Ocultas: " + nHidden), 15, Main.SOFT, false);
            hid.setGravity(Gravity.CENTER);
            hid.setBackground(act.round(Main.BTN, 18));
            hid.setPadding((int) (16 * act.s), (int) (8 * act.s), (int) (16 * act.s), (int) (8 * act.s));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
            hlp.rightMargin = (int) (10 * act.s);
            bar.addView(hid, hlp);
            hid.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { manageHidden(new Runnable() { public void run() { closeDrawer(); openDrawer(); } }); }
            });
        }
        TextView close = act.tv("Cerrar  ✕", 15, Main.SOFT, false);
        close.setGravity(Gravity.CENTER);
        close.setBackground(act.round(Main.BTN, 18));
        close.setPadding((int) (16 * act.s), (int) (8 * act.s), (int) (16 * act.s), (int) (8 * act.s));
        bar.addView(close, new LinearLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2);
        clp.gravity = Gravity.TOP | Gravity.RIGHT;
        clp.rightMargin = (int) (24 * act.s);
        clp.topMargin = (int) (16 * act.s);
        act.drawer.addView(bar, clp);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { closeDrawer(); }
        });

        final PackageManager pm = act.getPackageManager();
        GridView grid = new GridView(act);
        grid.setNumColumns(act.vertical ? 4 : 6);
        grid.setVerticalSpacing((int) (18 * act.s));
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int p) { return shown.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p, View cv, ViewGroup parent) {
                LinearLayout cell;
                ImageView im;
                TextView lb;
                if (cv == null) {
                    float keep = act.s;
                    act.s = act.uiS;   // las celdas se crean después de abrir el cajón: mismo tamaño que el resto del cajón
                    cell = new LinearLayout(act);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.setPadding(0, (int) (6 * act.s), 0, (int) (6 * act.s));
                    im = new ImageView(act);
                    cell.addView(im, new LinearLayout.LayoutParams((int) (56 * act.s), (int) (56 * act.s)));
                    lb = act.tv("", 13, Main.SOFT, false);
                    lb.setGravity(Gravity.CENTER);
                    lb.setPadding((int) (4 * act.s), (int) (8 * act.s), (int) (4 * act.s), 0);
                    cell.addView(lb, new LinearLayout.LayoutParams(-1, -2));
                    act.s = keep;
                } else {
                    cell = (LinearLayout) cv;
                    im = (ImageView) cell.getChildAt(0);
                    lb = (TextView) cell.getChildAt(1);
                }
                ResolveInfo r = shown.get(p);
                Drawable d = act.barra.iconOf(r);
                im.setImageDrawable(d);
                lb.setText(r.loadLabel(pm));
                return cell;
            }
        });
        final ResolveInfo[] moving = new ResolveInfo[1];
        final TextView titleTv = title;
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int p, long id) {
                if (moving[0] != null) {
                    // modo «Mover»: la app elegida pasa al lugar tocado
                    ResolveInfo m = moving[0];
                    moving[0] = null;
                    shown.remove(m);
                    shown.add(Math.min(p, shown.size()), m);
                    act.saveManual(shown);
                    closeDrawer(); openDrawer();
                    return;
                }
                act.launch(shown.get(p));
            }
        });
        // Dejar presionada una app: ocultarla del cajón, abrir su información en Android o cambiarle el ícono.
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> a, View v, int p, long id) {
                final ResolveInfo r = shown.get(p);
                new TB(act, Main.dlg())
                    .setTitle(String.valueOf(r.loadLabel(pm)))
                    .setItems(new String[]{"Ocultar del cajón", "Desinstalar", "Información de la app", "Mover", "Editar ícono"}, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            if (w == 4) { editIcon(r); return; }
                            if (w == 3) {
                                moving[0] = r;
                                titleTv.setText(I18n.t("Toca el lugar donde quieres poner «" + r.loadLabel(pm) + "»"));
                                titleTv.setTextColor(Main.RED);
                                return;
                            }
                            if (w == 0) {
                                java.util.HashSet<String> h = hiddenApps();
                                h.add(compKey(r));
                                saveHidden(h);
                                act.toast("Oculta. Para volver a verla: Ajustes → Accesos y apps → Apps ocultas");
                                closeDrawer();
                                openDrawer();
                            } else if (w == 1) {
                                // Android pide confirmar; las apps del sistema no se pueden quitar (Android lo avisa)
                                try {
                                    act.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + r.activityInfo.packageName))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                                    closeDrawer();
                                } catch (Throwable e) { act.toast("No se pudo abrir el ajuste"); }
                            } else {
                                try {
                                    act.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + r.activityInfo.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                                } catch (Throwable e) { act.toast("No se pudo abrir el ajuste"); }
                            }
                        }
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
                return true;
            }
        });
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(-1, -1);
        glp.topMargin = (int) (76 * act.s);
        glp.leftMargin = (int) (16 * act.s);
        glp.rightMargin = (int) (16 * act.s);
        act.drawer.addView(grid, glp);

        act.root.addView(act.drawer, new FrameLayout.LayoutParams(-1, -1));
    }

    // ── apps ocultas del cajón ──

    /** Clave de una app del cajón: paquete/actividad (una app puede tener varios íconos). */
    static String compKey(ResolveInfo r) { return r.activityInfo.packageName + "/" + r.activityInfo.name; }

    java.util.HashSet<String> hiddenApps() {
        java.util.HashSet<String> out = new java.util.HashSet<String>();
        for (String k : act.prefs.getString("hidden_apps", "").split("\n")) if (k.length() > 0) out.add(k);
        return out;
    }

    void saveHidden(java.util.Set<String> set) {
        StringBuilder b = new StringBuilder();
        for (String k : set) { if (b.length() > 0) b.append('\n'); b.append(k); }
        act.prefs.edit().putString("hidden_apps", b.toString()).apply();
    }

    /** Lista de todas las apps con casillas y buscador para elegir cuáles se ocultan del cajón. */
    void manageHidden(final Runnable after) {
        float keep = act.s;
        act.s = act.uiS;
        try { manageHidden0(after); } finally { act.s = keep; }
    }

    void manageHidden0(final Runnable after) {
        act.loadApps();
        final PackageManager pm = act.getPackageManager();
        final java.util.HashSet<String> sel = hiddenApps();
        final HashMap<ResolveInfo, String> labels = new HashMap<ResolveInfo, String>();
        for (ResolveInfo r : act.apps) labels.put(r, String.valueOf(r.loadLabel(pm)));
        // primero las que ya están ocultas, luego el resto (ya vienen en orden alfabético)
        final List<ResolveInfo> all = new ArrayList<ResolveInfo>();
        for (ResolveInfo r : act.apps) if (sel.contains(compKey(r))) all.add(r);
        for (ResolveInfo r : act.apps) if (!sel.contains(compKey(r))) all.add(r);
        final List<ResolveInfo> view = new ArrayList<ResolveInfo>(all);
        final HashMap<String, Drawable> icons = new HashMap<String, Drawable>();
        final int fg = Main.LIGHT ? 0xFF1A1A1A : Color.WHITE;

        final BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return view.size(); }
            public Object getItem(int p) { return view.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p, View cv, ViewGroup parent) {
                float keep = act.s;
                act.s = act.uiS;
                try { return row(p); } finally { act.s = keep; }
            }
            private View row(int p) {
                ResolveInfo r = view.get(p);
                String k = compKey(r);
                LinearLayout row = new LinearLayout(act);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding((int) (8 * act.s), (int) (8 * act.s), (int) (8 * act.s), (int) (8 * act.s));
                Drawable d = icons.get(k);
                if (d == null) { try { d = act.barra.iconOf(r); } catch (Throwable e) { d = null; } if (d != null) icons.put(k, d); }
                ImageView iv = new ImageView(act);
                iv.setImageDrawable(d);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                row.addView(iv, new LinearLayout.LayoutParams((int) (34 * act.s), (int) (34 * act.s)));
                TextView t = new TextView(act);
                t.setText(labels.get(r));
                t.setTextColor(fg);
                t.setTextSize(TypedValue.COMPLEX_UNIT_PX, 17 * act.s);
                t.setSingleLine(true);
                t.setPadding((int) (14 * act.s), 0, (int) (8 * act.s), 0);
                row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                android.widget.CheckBox cb = new android.widget.CheckBox(act);
                cb.setChecked(sel.contains(k));
                cb.setClickable(false);
                cb.setFocusable(false);
                row.addView(cb, new LinearLayout.LayoutParams(-2, -2));
                return row;
            }
        };

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * act.s);
        box.setPadding(pad, pad / 2, pad, 0);
        final android.widget.EditText q = act.mant.field();
        q.setSingleLine(true);
        q.setHint(I18n.t("Buscar app"));
        box.addView(q, new LinearLayout.LayoutParams(-1, -2));
        android.widget.ListView lv = new android.widget.ListView(act);
        lv.setAdapter(ad);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int p, long id) {
                String k = compKey(view.get(p));
                if (!sel.remove(k)) sel.add(k);
                ad.notifyDataSetChanged();
            }
        });
        box.addView(lv, new LinearLayout.LayoutParams(-1, (int) (250 * act.s)));
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            public void onTextChanged(CharSequence c, int a, int b, int d) { }
            public void afterTextChanged(android.text.Editable e) {
                String f = e.toString().trim().toLowerCase(I18n.loc);
                view.clear();
                for (ResolveInfo r : all) if (f.length() == 0 || labels.get(r).toLowerCase(I18n.loc).contains(f)) view.add(r);
                ad.notifyDataSetChanged();
            }
        });

        new TB(act, Main.dlg())
            .setTitle("Apps ocultas en el cajón")
            .setView(box)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                // conserva las ocultas que ya no están instaladas (si se reinstalan, siguen ocultas)
                saveHidden(sel);
                act.toast(sel.isEmpty() ? I18n.t("Se muestran todas las apps") : I18n.t("Apps ocultas: " + sel.size()));
                if (after != null) after.run();
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    void closeDrawer() {
        if (act.drawer != null) {
            act.root.removeView(act.drawer);
            act.drawer = null;
        }
    }

    void editIcon(ResolveInfo r) {
        float keep = act.s;
        act.s = act.uiS;
        try { editIcon0(r); } finally { act.s = keep; }
    }

    void editIcon0(ResolveInfo r) {
        final String key = AppIcons.key(r.activityInfo.packageName, r.activityInfo.name);
        final Drawable stock = act.barra.stockIcon(r);
        // lo que se va a guardar: [0] = tema claro, [1] = tema oscuro; null = el ícono de siempre
        final Bitmap[] img = {AppIcons.get(act, key, true), AppIcons.get(act, key, false)};
        final boolean[] same = {!AppIcons.separate(act, key)};
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) (24 * act.s), (int) (4 * act.s), (int) (24 * act.s), 0);
        final Runnable[] draw = new Runnable[1];
        draw[0] = new Runnable() { public void run() {
            float keep = act.s;
            act.s = act.uiS;   // se vuelve a dibujar al tocar: mismo tamaño que el resto del cajón
            try { iconEditorView(box, stock, img, same, draw[0]); } finally { act.s = keep; }
        }};
        draw[0].run();
        TB b = new TB(act, Main.dlg()).raw();
        b.setTitle(I18n.t("Editar ícono") + "  ·  " + r.loadLabel(act.getPackageManager()))
            .setView(box)
            .setPositiveButton(I18n.t("Guardar"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                // 2.41: «Uno para cada tema» sin ninguna imagen elegida no guarda nada (los dos quedan con el de siempre)
                // y al volver a abrir sale «El mismo en los dos temas»; se avisa para que no parezca que se perdió
                if (img[0] == null && img[1] == null && !AppIcons.has(act, key)) {
                    act.toast("No elegiste ninguna imagen: el ícono queda como estaba. Toca Claro u Oscuro para elegir una");
                    return;
                }
                saveIcon(key, same[0], img[0], img[1]);
            }})
            .setNegativeButton(I18n.t("Cancelar"), null);
        if (AppIcons.has(act, key)) b.setNeutralButton(I18n.t("Restablecer"), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { saveIcon(key, true, null, null); }
        });
        b.show();
    }

    /** Contenido del editor: «el mismo / uno para cada tema» y cómo se ve el ícono sobre cada tema. */
    void iconEditorView(final LinearLayout box, Drawable stock, final Bitmap[] img, final boolean[] same, final Runnable redraw) {
        box.removeAllViews();
        LinearLayout seg = new LinearLayout(act);
        seg.setBackground(act.round(Main.BTN, 18));
        int p = (int) (3 * act.s);
        seg.setPadding(p, p, p, p);
        String[] opts = {"El mismo en los dos temas", "Uno para cada tema"};
        for (int i = 0; i < 2; i++) {
            final boolean one = i == 0, sel = one == same[0];
            TextView o = act.tv(opts[i], 14, sel ? Color.WHITE : Main.SOFT, sel);
            o.setGravity(Gravity.CENTER);
            o.setPadding((int) (10 * act.s), (int) (9 * act.s), (int) (10 * act.s), (int) (9 * act.s));
            if (sel) o.setBackground(act.round(Main.RED, 15));
            o.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (one == same[0]) return;
                same[0] = one;
                if (one) {
                    // un solo ícono: el que se ve ahora (o, si ese es el de siempre, el del otro tema)
                    int now = Main.LIGHT ? 0 : 1;
                    Bitmap keep = img[now] != null ? img[now] : img[1 - now];
                    img[0] = img[1] = keep;
                }
                redraw.run();
            }});
            seg.addView(o, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        box.addView(seg, new LinearLayout.LayoutParams(-1, -2));

        // vista previa sobre el fondo de cada tema; tocarla elige la imagen
        LinearLayout row = new LinearLayout(act);
        for (int i = 0; i < 2; i++) {
            final int t = i;
            boolean light = t == 0;
            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(0, (int) (14 * act.s), 0, (int) (12 * act.s));
            col.setBackground(act.round(light ? 0xFFE9ECF1 : 0xFF15171C, 16));   // el fondo de los temas claro y oscuro
            ImageView iv = new ImageView(act);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (img[t] != null) iv.setImageBitmap(img[t]);
            else {
                Drawable sd = stock;   // una copia para cada vista previa (un Drawable no se comparte entre dos vistas)
                if (sd != null && sd.getConstantState() != null) sd = sd.getConstantState().newDrawable();
                iv.setImageDrawable(sd);
            }
            col.addView(iv, new LinearLayout.LayoutParams((int) (64 * act.s), (int) (64 * act.s)));
            TextView cap = act.tv(light ? "Claro" : "Oscuro", 14, light ? 0xFF3A404C : 0xFFC5C8CE, false);
            cap.setGravity(Gravity.CENTER);
            cap.setPadding(0, (int) (10 * act.s), 0, 0);
            col.addView(cap, new LinearLayout.LayoutParams(-1, -2));
            col.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                String title = same[0] ? "Ícono para los dos temas" : t == 0 ? "Ícono para el tema claro" : "Ícono para el tema oscuro";
                iconSource(title, img[t] != null, new Main.BmpCb() { public void on(Bitmap b) {
                    if (same[0]) img[0] = img[1] = b;
                    else img[t] = b;   // null = el ícono de siempre
                    redraw.run();
                }});
            }});
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i == 0) lp.rightMargin = (int) (12 * act.s);
            row.addView(col, lp);
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = (int) (14 * act.s);
        box.addView(row, rlp);
        TextView hint = act.tv("Toca un ícono para cambiarlo. Mejor una imagen PNG cuadrada con fondo transparente", 13, Main.MUTED, false);
        hint.setSingleLine(false);
        hint.setEllipsize(null);
        hint.setLineSpacing(0, 1.15f);
        hint.setPadding(0, (int) (12 * act.s), 0, (int) (4 * act.s));
        box.addView(hint, new LinearLayout.LayoutParams(-1, -2));
    }

    /** De dónde sale la imagen: la memoria o una USB, la galería o el ícono de siempre (b = null). */
    void iconSource(String title, boolean hasOwn, final Main.BmpCb cb) {
        String[] items = hasOwn ? new String[]{"Memoria / USB", "Galería", "Ícono original"} : new String[]{"Memoria / USB", "Galería"};
        new TB(act, Main.dlg())
            .setTitle(title)
            .setItems(items, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                final Main.ImageCb read = new Main.ImageCb() { public void on(CarPhoto.Opener o) { readIcon(o, cb); } };
                if (w == 2) cb.on(null);
                else if (w == 0) browseIconFiles(read);
                else {
                    try {
                        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.setType("image/*");
                        act.iconWait = read;
                        act.startActivityForResult(Intent.createChooser(i, I18n.t("Elige la imagen")), Main.REQ_ICON);
                    } catch (Throwable e) { act.iconWait = null; browseIconFiles(read); }
                }
            }})
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Abre la imagen en segundo plano y la deja cuadrada, del tamaño de un ícono. */
    void readIcon(final CarPhoto.Opener o, final Main.BmpCb cb) {
        final Main.ProgressDialogLite pd = act.new ProgressDialogLite("Abriendo la imagen…");
        new Thread(new Runnable() { public void run() {
            Bitmap b = null;
            try {
                Bitmap src = CarPhoto.decode(o);
                b = AppIcons.fit(src);
                src.recycle();
            } catch (Throwable e) { Guard.log("Ícono propio: " + e); }
            final Bitmap fb = b;
            act.runOnUiThread(new Runnable() { public void run() {
                pd.dismiss();
                if (fb == null) act.toast("No se pudo abrir la imagen");
                else cb.on(fb);
            }});
        }}).start();
    }

    /** Las imágenes de la memoria y de las USB con su miniatura (también las pequeñas: un ícono pesa poco). */
    void browseIconFiles(final Main.ImageCb cb) {
        if (Canal.PLAY && Store.saf()) { act.pickImageDocument(Main.REQ_ICON, cb); return; }
        act.findImages(0, "Buscando imágenes…", new Main.FilesCb() { public void on(List<File> found) {
            if (found.isEmpty()) { act.toast("No encontré imágenes (.png/.jpg). Cópialas a la memoria USB o a Download."); return; }
            float keep = act.s;
            act.s = act.uiS;
            try { imageList(found, cb); } finally { act.s = keep; }
        }});
    }

    void imageList(List<File> found, final Main.ImageCb cb) {
        final List<File> list = new ArrayList<File>(found.subList(0, Math.min(found.size(), 120)));
        final HashMap<File, Bitmap> thumbs = new HashMap<File, Bitmap>();
        final java.util.HashSet<File> asked = new java.util.HashSet<File>();
        // miniaturas de a una en segundo plano: una foto grande tarda y la lista no se traba
        final java.util.concurrent.ExecutorService work = java.util.concurrent.Executors.newSingleThreadExecutor();
        final int px = (int) (44 * act.s);
        BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int p) { return list.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p, View cv, ViewGroup parent) {
                float keep = act.s;
                act.s = act.uiS;
                try { return row(p); } finally { act.s = keep; }
            }
            private View row(int p) {
                final File f = list.get(p);
                LinearLayout row = new LinearLayout(act);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding((int) (24 * act.s), (int) (8 * act.s), (int) (20 * act.s), (int) (8 * act.s));
                ImageView iv = new ImageView(act);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                Bitmap b = thumbs.get(f);
                if (b != null) iv.setImageBitmap(b);
                else if (asked.add(f)) {
                    try {
                        work.execute(new Runnable() { public void run() {
                            final Bitmap t = AppIcons.thumb(f, px);
                            if (t != null) act.runOnUiThread(new Runnable() { public void run() { thumbs.put(f, t); notifyDataSetChanged(); } });
                        }});
                    } catch (Throwable ignored) { Guard.soft(ignored); }   // la lista ya se cerró
                }
                row.addView(iv, new LinearLayout.LayoutParams(px, px));
                LinearLayout txt = new LinearLayout(act);
                txt.setOrientation(LinearLayout.VERTICAL);
                txt.setPadding((int) (14 * act.s), 0, 0, 0);
                TextView name = act.tv("", 16, Main.TEXT, false);
                name.setText(f.getName());   // nombres de archivo: no se traducen
                txt.addView(name);
                TextView where = act.tv("", 12, Main.MUTED, false);
                where.setText(f.getParentFile() != null ? f.getParentFile().getName() : "");
                where.setPadding(0, (int) (4 * act.s), 0, 0);
                txt.addView(where);
                row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                return row;
            }
        };
        AlertDialog d = new TB(act, Main.dlg())
            .setTitle("Elige la imagen")
            .setAdapter(ad, new DialogInterface.OnClickListener() { public void onClick(DialogInterface di, int w) {
                final File f = list.get(w);
                cb.on(new CarPhoto.Opener() { public InputStream open() throws Exception { return new java.io.FileInputStream(f); } });
            }})
            .setNegativeButton("Cancelar", null)
            .show();
        d.setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface di) { work.shutdownNow(); } });
    }

    /** Apps del cajón sin iGARAGE (para los ganchos de prueba de íconos). */
    List<ResolveInfo> iconTestApps() {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> out = new ArrayList<ResolveInfo>();
        for (ResolveInfo r : act.getPackageManager().queryIntentActivities(i, 0))
            if (!r.activityInfo.packageName.startsWith("com.igarage.launcher") && !r.activityInfo.packageName.startsWith(act.getPackageName())) out.add(r);
        Collections.sort(out, new Comparator<ResolveInfo>() {
            public int compare(ResolveInfo a, ResolveInfo b) { return a.activityInfo.packageName.compareTo(b.activityInfo.packageName); }
        });
        return out;
    }

    /**
     * Gancho de prueba «icono-demo:1»: ícono propio (claro = cuadro rojo, oscuro = cuadro azul, con la inicial) a todas
     * las apps del cajón, así la regresión los ve en el cajón y en la barra; «icono-demo:0» los quita.
     */
    void iconDemo(boolean on) {
        for (ResolveInfo r : iconTestApps()) {
            String key = AppIcons.key(r.activityInfo.packageName, r.activityInfo.name);
            if (!on) { saveIconQuiet(key, true, null, null); continue; }
            String ch = String.valueOf(r.loadLabel(act.getPackageManager()));
            ch = ch.length() > 0 ? ch.substring(0, 1).toUpperCase(Main.ES) : "?";
            saveIconQuiet(key, false, demoIcon(0xFFE53935, ch), demoIcon(0xFF1E88E5, ch));
        }
        act.prefs.edit().putLong("app_icons_at", System.currentTimeMillis()).apply();
        boolean open = act.drawer != null;
        act.rebuild();
        if (open) openDrawer();
    }

    static Bitmap demoIcon(int color, String ch) {
        Bitmap b = Bitmap.createBitmap(AppIcons.SIZE, AppIcons.SIZE, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        float r = AppIcons.SIZE * 0.22f;
        c.drawRoundRect(new android.graphics.RectF(12, 12, AppIcons.SIZE - 12, AppIcons.SIZE - 12), r, r, p);
        p.setColor(Color.WHITE);
        p.setTextSize(AppIcons.SIZE * 0.5f);
        p.setTextAlign(android.graphics.Paint.Align.CENTER);
        p.setFakeBoldText(true);
        c.drawText(ch, AppIcons.SIZE / 2f, AppIcons.SIZE / 2f - (p.ascent() + p.descent()) / 2f, p);
        return b;
    }

    void saveIconQuiet(String key, boolean same, Bitmap light, Bitmap dark) {
        try { AppIcons.save(act, key, same, light, same ? null : dark); }
        catch (Throwable e) { Guard.log("Ícono de prueba: " + e); }
    }

    /** Guarda (o, con los dos en null, quita) el ícono propio y vuelve a dibujar el cajón y la pantalla de inicio. */
    void saveIcon(String key, boolean same, Bitmap light, Bitmap dark) {
        try { AppIcons.save(act, key, same, light, same ? null : dark); }
        catch (Throwable e) { Guard.log("Guardar ícono propio: " + e); act.toast("No se pudo guardar el ícono"); }
        act.prefs.edit().putLong("app_icons_at", System.currentTimeMillis()).apply();   // avisa a la copia automática
        boolean open = act.drawer != null;
        act.rebuild();   // los botones de la barra que abren esta app
        if (open) openDrawer();
    }
}
