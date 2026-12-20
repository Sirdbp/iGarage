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
final class Personalizacion {
    final Main act;

    Personalizacion(Main act) { this.act = act; }
   // orientación en la que se eligió: al girar la pantalla vuelve a la actual

    // El panel de conexión se abre y se pliega a mano desde el mapa: no cuenta para marcar el tema «en uso».
    private boolean themeInUse(Main.FreeTheme t) {
        return !act.auroraUi.premiumActive() && act.prefs.getBoolean("show_car", true) == t.car && act.prefs.getBoolean("show_player", true)
            && "left".equals(act.prefs.getString("player_side", "right")) == t.left
            && "auto".equals(act.prefs.getString("nav_btn_side", "auto"))
            && (t.car || (act.prefs.getBoolean("map_gauge", false) == t.gauge && act.prefs.getBoolean("car_speed", true)
                && t.corner.equals(act.prefs.getString("map_gauge_corner", "auto"))))
            && (t.compact ? "compact" : "normal").equals(act.prefs.getString("dock_mode", "normal"));
    }

    void applyFreeTheme(Main.FreeTheme t) {
        SharedPreferences.Editor e = act.prefs.edit()
            .putBoolean("show_car", t.car).putBoolean("show_player", true)
            .putString("player_side", t.left ? "left" : "right")
            .putString("nav_btn_side", "auto")
            .putBoolean("aa_panel_open", t.panel)
            .putString("dock_mode", t.compact ? "compact" : "normal")
            .remove("premium_theme");   // un tema gratis quita el premium
        if (!t.car) e.putBoolean("map_gauge", t.gauge).putBoolean("car_speed", true).putString("map_gauge_corner", t.corner);
        e.apply();
        act.rebuild();
        act.showSettings(Main.C_STYLE);
        act.toast(I18n.t("Tema aplicado:") + " " + I18n.t(t.name));
    }

    /** Grupo de botones tipo «segmented» suelto (sin fila de ajuste). */
    LinearLayout segGroup(String[] opts, int sel, final Main.IntCb cb) {
        LinearLayout g = new LinearLayout(act);
        g.setBackground(act.round(Main.BTN, 18));
        int pp = (int) (3 * act.s);
        g.setPadding(pp, pp, pp, pp);
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            boolean on = i == sel;
            TextView o = act.tv(opts[i], 13, on ? Color.WHITE : Main.SOFT, on);
            o.setGravity(Gravity.CENTER);
            o.setText(o.getText() + " ");
            o.setEllipsize(null);
            o.setPadding((int) (16 * act.s), (int) (7 * act.s), (int) (13 * act.s), (int) (7 * act.s));
            if (on) o.setBackground(act.round(Main.RED, 15));
            o.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cb.on(idx); } });
            g.addView(o);
        }
        return g;
    }

    void catStyle(LinearLayout body) {
        secThemeOwn(body);   // 2.42: lo propio del tema premium puesto (antes en Pantalla de inicio)
        TextView intro = act.tv("Cambia el aspecto de la pantalla de inicio con un toque. Puedes seguir ajustando cada detalle en las demás secciones.", 13, Main.MUTED, false);
        multiLine(intro);
        intro.setPadding((int) (6 * act.s), 0, (int) (6 * act.s), (int) (10 * act.s));
        body.addView(intro);

        // 2.42: pestañas Temas gratis | Temas premium (se abre en la del tema en uso) y, a la derecha, Horizontal | Vertical
        if (act.stylePreview >= 0 && act.stylePreviewFor != act.vertical) act.stylePreview = -1;
        final boolean portrait = act.stylePreview < 0 ? act.vertical : act.stylePreview == 1;
        final int tab = act.styleTab >= 0 ? act.styleTab : act.auroraUi.premiumActive() ? 1 : 0;
        LinearLayout tabs = new LinearLayout(act);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.addView(segGroup(new String[]{"Temas gratis", "Temas premium"}, tab, new Main.IntCb() { public void on(int i) {
            act.styleTab = i;
            act.settingsScroll = null;   // la otra pestaña empieza arriba
            act.showSettings(Main.C_STYLE);
        }}));
        tabs.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
        tabs.addView(segGroup(new String[]{"Horizontal", "Vertical"}, portrait ? 1 : 0, new Main.IntCb() { public void on(int i) {
            act.stylePreview = i;
            act.stylePreviewFor = act.vertical;
            act.showSettings(Main.C_STYLE);
        }}));
        tabs.setPadding((int) (2 * act.s), 0, (int) (2 * act.s), (int) (12 * act.s));
        body.addView(tabs);
        if (tab == 1) { act.carbonoUi.premiumGallery(body, portrait); return; }

        // mismas reglas que la pantalla de inicio, para que la miniatura muestre lo que de verdad aparece
        boolean navShown = act.prefs.getInt("nav_btn_size", 0) != 3;
        String cm = act.prefs.getString("conn_buttons", "both");
        boolean hasPanel = !"none".equals(cm) || act.prefs.getBoolean("weather_on", true);
        boolean labels = act.prefs.getBoolean("dock_labels", true);
        boolean forceCompact = portrait && act.vertical && act.shortVertical;
        // horizontal: 2 por fila; vertical: las 4 en una fila (son altas)
        int perRow = portrait ? 4 : 2;
        float cellGap = portrait ? 10 : 12;
        LinearLayout rowL = null;
        for (int i = 0; i < Main.FREE_THEMES.length; i++) {
            final Main.FreeTheme t = Main.FREE_THEMES[i];
            if (i % perRow == 0) {
                rowL = new LinearLayout(act);
                rowL.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.bottomMargin = (int) (cellGap * act.s);
                body.addView(rowL, rlp);
            }
            boolean inUse = themeInUse(t);
            LinearLayout cell = new LinearLayout(act);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setBackground(act.round(inUse ? Main.RED_DARK : Main.CARD, 16));
            int cp = (int) ((portrait ? 8 : 10) * act.s);
            cell.setPadding(cp, cp, cp, (int) (12 * act.s));
            ThemeThumb th = new ThemeThumb(act, act.s, portrait, t.car, t.left, t.gauge, "bl".equals(t.corner),
                t.compact || forceCompact, t.left, navShown, labels, t.panel && hasPanel);
            th.selected = inUse;
            cell.addView(th, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout nameRow = new LinearLayout(act);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            nameRow.setPadding((int) (4 * act.s), (int) (10 * act.s), (int) (4 * act.s), 0);
            TextView nm = act.tv(t.name, portrait ? 14 : 15, Main.TEXT, true);
            multiLine(nm);
            nameRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
            if (inUse && !portrait) {
                TextView badge = act.tv("En uso", 11, 0xFFFFFFFF, true);
                badge.setBackground(act.round(Main.RED, 10));
                badge.setPadding((int) (8 * act.s), (int) (2 * act.s), (int) (8 * act.s), (int) (2 * act.s));
                nameRow.addView(badge);
            }
            cell.addView(nameRow);
            if (inUse && portrait) {
                // celda angosta: la etiqueta va debajo del nombre para que no lo corte
                TextView badge = act.tv("En uso", 11, 0xFFFFFFFF, true);
                badge.setBackground(act.round(Main.RED, 10));
                badge.setPadding((int) (8 * act.s), (int) (2 * act.s), (int) (8 * act.s), (int) (2 * act.s));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
                blp.leftMargin = (int) (4 * act.s);
                blp.topMargin = (int) (4 * act.s);
                cell.addView(badge, blp);
            }
            // la descripción completa, sin cortar: dice exactamente lo que cambia al aplicar el tema
            TextView ds = act.tv(portrait ? t.descV : t.descH, 12, Main.MUTED, false);
            multiLine(ds);
            ds.setLineSpacing(2 * act.s, 1f);
            ds.setPadding((int) (4 * act.s), (int) (3 * act.s), (int) (4 * act.s), 0);
            cell.addView(ds);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i % perRow != perRow - 1) clp.rightMargin = (int) (cellGap * act.s);
            rowL.addView(cell, clp);
            cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { applyFreeTheme(t); }
            });
        }
    }

    static void multiLine(TextView v) {
        v.setSingleLine(false);
        v.setMaxLines(6);
        v.setEllipsize(null);
    }

    /** Respuesta al tocar: onda del color de acento (Android 5+) y la vista se hunde un poco mientras se presiona. */
    static void pressFx(final View v, float radiusPx) {
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
            mask.setColor(0xFFFFFFFF);
            mask.setCornerRadius(radiusPx);
            android.graphics.drawable.Drawable bg = v.getBackground();
            v.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Aurora.a(Main.RED, 0.22f)), bg, mask));
        }
        v.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View x, android.view.MotionEvent e) {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) x.animate().scaleX(.985f).scaleY(.985f).setDuration(90).start();
            else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
            return false;
        }});
    }

    LinearLayout section(LinearLayout body, String name) {
        TextView h2 = act.tv(I18n.t(name).toUpperCase(I18n.loc).replace("IGARAGE", "iGARAGE"), 11, Main.RED, true);   // títulos de grupo en el color de acento
        h2.setPadding((int) (6 * act.s), (int) (10 * act.s), 0, (int) (8 * act.s));
        body.addView(h2);
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(act.round(Main.CARD, 16));
        card.setPadding((int) (18 * act.s), (int) (4 * act.s), (int) (18 * act.s), (int) (4 * act.s));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = (int) (10 * act.s);
        body.addView(card, lp);
        return card;
    }

    LinearLayout rowBase(LinearLayout card, String title, String sub) {
        if (card.getChildCount() > 0) {
            View d = new View(act);
            d.setBackgroundColor(Main.BTN);
            card.addView(d, new LinearLayout.LayoutParams(-1, Math.max(1, (int) act.s)));
        }
        LinearLayout r = new LinearLayout(act);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, (int) (12 * act.s), 0, (int) (12 * act.s));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        // separación con el control de la derecha: con letra XL el texto quedaba pegado a los botones (2.19)
        col.setPadding(0, 0, (int) (16 * act.s), 0);
        TextView t = act.tv(title, 15, Main.TEXT, true);
        t.setSingleLine(false);
        col.addView(t);
        if (sub != null && sub.length() > 0) {
            TextView st = act.tv(sub, 12, Main.MUTED, false);
            st.setSingleLine(false);
            st.setPadding(0, (int) (3 * act.s), 0, 0);
            col.addView(st);
        }
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    void row(LinearLayout card, String title, String sub, String value, final Runnable onClick) {
        LinearLayout r = rowBase(card, title, sub);
        if (value != null) {
            // el valor en una píldora, alineada a la derecha (vacío: solo el espacio, sin píldora)
            LinearLayout vb = new LinearLayout(act);
            vb.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            vb.setPadding((int) (12 * act.s), 0, (int) (6 * act.s), 0);
            if (!value.trim().isEmpty()) {
                TextView v = act.tv(value, 14, Main.TEXT, false);
                v.setSingleLine(true);
                v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                v.setBackground(act.round(Main.BTN, 14));
                v.setPadding((int) (12 * act.s), (int) (5 * act.s), (int) (12 * act.s), (int) (5 * act.s));
                vb.addView(v, new LinearLayout.LayoutParams(-2, -2));
            }
            r.addView(vb, new LinearLayout.LayoutParams((int) (220 * act.s), -2));
        }
        if (onClick != null) {
            pressFx(r, 10 * act.s);
            ImageView ch = act.icon("chevron_right", 20);
            ch.setAlpha(0.6f);
            r.addView(ch, new LinearLayout.LayoutParams((int) (20 * act.s), (int) (20 * act.s)));
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onClick.run(); } });
        }
    }

    /** Fila que muestra la opción elegida y abre una lista para cambiarla (cuando las opciones no caben en botones). */
    void choice(LinearLayout card, final String title, String sub, final String[] opts, final int sel, final Main.IntCb cb) {
        row(card, title, sub, I18n.t(opts[Math.max(0, Math.min(opts.length - 1, sel))]), new Runnable() { public void run() {
            String[] tr = new String[opts.length];
            for (int i = 0; i < opts.length; i++) tr[i] = I18n.t(opts[i]);
            new TB(act, Main.dlg()).raw()
                .setTitle(I18n.t(title))
                .setSingleChoiceItems(tr, sel, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    d.dismiss();
                    cb.on(w);
                }})
                .show();
        }});
    }

    void segmented(LinearLayout card, String title, String sub, String[] opts, int sel, final Main.IntCb cb) {
        LinearLayout r = rowBase(card, title, sub);
        LinearLayout g = new LinearLayout(act);
        g.setBackground(act.round(Main.BTN, 18));
        int p = (int) (3 * act.s);
        g.setPadding(p, p, p, p);
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            TextView o = act.tv(opts[i], 13, i == sel ? Color.WHITE : Main.SOFT, i == sel);
            o.setGravity(Gravity.CENTER);
            // en Android 11+ la «o» final salía cortada («Clarc»): un espacio al final le da aire a la última letra
            o.setText(o.getText() + " ");
            o.setEllipsize(null);
            o.setPadding((int) (15 * act.s), (int) (7 * act.s), (int) (12 * act.s), (int) (7 * act.s));
            if (i == sel) o.setBackground(act.round(Main.RED, 15));
            o.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cb.on(idx); } });
            g.addView(o);
        }
        r.addView(g);
    }

    void toggle(LinearLayout card, String title, String sub, final boolean on, final Main.IntCb cb) {
        LinearLayout r = rowBase(card, title, sub);
        FrameLayout sw = new FrameLayout(act);
        sw.setBackground(act.round(on ? Main.RED : Main.BTN, 14));
        View knob = new View(act);
        GradientDrawable k = new GradientDrawable();
        k.setShape(GradientDrawable.OVAL);
        k.setColor(Color.WHITE);
        knob.setBackground(k);
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s));
        klp.gravity = (on ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL;
        klp.leftMargin = klp.rightMargin = (int) (3 * act.s);
        sw.addView(knob, klp);
        r.addView(sw, new LinearLayout.LayoutParams((int) (50 * act.s), (int) (28 * act.s)));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cb.on(on ? 0 : 1); } });
    }

    // ── 2.42 (Bloque 28, #91): las opciones según el tema puesto ──
    // Cada tema premium arma la pantalla con su propio código y solo usa parte de las opciones de Pantalla de inicio y
    // Barra de apps. Las que no usa se ven atenuadas, no se pueden tocar y dicen por qué; vuelven solas al cambiar de tema.

    /** El tema premium en uso, o null con un tema gratis (el diseño clásico, donde todo aplica). */
    private String themeId() { return act.auroraUi.premiumActive() ? act.prefs.getString("premium_theme", Aurora.ID) : null; }

    /** Por qué la opción no cambia nada con el tema puesto (en español, con el nombre del tema), o null si aplica. */
    String themeOff(String opt) {
        String id = themeId();
        if (id == null) return null;
        boolean au = Aurora.ID.equals(id), cob = Cobalto.ID.equals(id), fa = Faro.ID.equals(id), cb = Carbono.ID.equals(id),
            cd = Prem.cardsId(id), ck = Cockpit.ID.equals(id), mg = Mirage.ID.equals(id);
        String r = null;
        if (mg) {
            // Mirage Glass: usa el velocímetro (sus 3 estilos), los nombres de la barra y ocultar el reproductor
            if ("player_side".equals(opt)) r = "Con {} las tarjetas tienen un lugar fijo";
            else if ("show_car".equals(opt)) r = "{} no tiene tarjeta del vehículo";
            else if ("map_gauge".equals(opt)) r = "{} tiene su propio velocímetro";
            else if ("nav_btn".equals(opt)) r = "Con {} se navega con «Ir a…» del mapa";
            else if ("oil_home".equals(opt)) r = "{} tiene su propia tarjeta de mantenimientos";
            else if ("center_card".equals(opt)) r = "Con {} la ventana muestra el mapa o tu celular";
            return r == null ? null : r.replace("{}", Prem.name(id));
        }
        if ("player_side".equals(opt)) r = cb ? "Con {} el reproductor va sobre el mapa" : au || cob || fa ? "Con {} las tarjetas tienen un lugar fijo" : null;
        else if ("show_player".equals(opt)) r = au || cob ? "Con {} las tarjetas tienen un lugar fijo" : null;
        else if ("show_car".equals(opt)) r = au || cob ? "Con {} las tarjetas tienen un lugar fijo" : fa || cb ? "{} siempre muestra tu vehículo" : "{} no tiene tarjeta del vehículo";
        else if ("speedo".equals(opt)) r = cb || cd || ck ? "{} tiene su propio velocímetro" : null;
        else if ("map_gauge".equals(opt)) r = "{} tiene su propio velocímetro";
        else if ("nav_btn".equals(opt)) r = fa || cb || cd || ck ? "Con {} se navega con «Ir a…» del mapa" : null;
        else if ("dock_labels".equals(opt)) r = au || cob || fa || cb ? "La barra de {} no tiene espacio para los nombres" : null;
        else if ("oil_home".equals(opt)) r = fa || cb || cd || ck ? "{} tiene su propia tarjeta de mantenimientos" : null;
        return r == null ? null : r.replace("{}", Prem.name(id));
    }

    /** Atenúa la última fila de la tarjeta: no se puede tocar, dice por qué debajo del texto y al tocarla lo repite. */
    void dimLast(LinearLayout card, final String why) {
        if (why == null || card == null) return;
        LinearLayout r = null;
        for (int i = card.getChildCount() - 1; i >= 0 && r == null; i--)
            if (card.getChildAt(i) instanceof LinearLayout) r = (LinearLayout) card.getChildAt(i);
        if (r == null) return;
        lockTree(r);
        r.setAlpha(0.42f);
        if (r.getChildCount() > 0 && r.getChildAt(0) instanceof LinearLayout) {
            TextView w = act.tv(why, 12, Main.SOFT, false);
            w.setSingleLine(false);
            w.setTypeface(Typeface.create("sans-serif", Typeface.ITALIC));
            w.setPadding(0, (int) (4 * act.s), 0, 0);
            ((LinearLayout) r.getChildAt(0)).addView(w);
        }
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.toast(why); } });
    }

    static void lockTree(View v) {
        v.setOnClickListener(null);
        v.setOnLongClickListener(null);
        v.setClickable(false);
        v.setLongClickable(false);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) lockTree(((ViewGroup) v).getChildAt(i));
    }

    /** Arriba de Pantalla de inicio y Barra de apps con un tema premium: cuál está puesto y qué significa lo atenuado. */
    void themeBanner(LinearLayout body) {
        String id = themeId();
        if (id == null) return;
        LinearLayout b = new LinearLayout(act);
        b.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable d = act.round(Main.RED_DARK, 16);
        d.setStroke(Math.max(1, (int) act.s), (Main.RED & 0x00FFFFFF) | 0x55000000);
        b.setBackground(d);
        b.setPadding((int) (16 * act.s), (int) (12 * act.s), (int) (12 * act.s), (int) (12 * act.s));
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, (int) (12 * act.s), 0);
        TextView t = act.tv("Tema en uso: " + Prem.name(id), 15, Main.TEXT, true);
        t.setSingleLine(false);
        col.addView(t);
        TextView st = act.tv("Las opciones atenuadas no cambian nada con este tema. Vuelven a funcionar si cambias de tema.", 12, Main.SOFT, false);
        st.setSingleLine(false);
        st.setPadding(0, (int) (3 * act.s), 0, 0);
        col.addView(st);
        b.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView btn = act.tv("Cambiar tema", 13, Main.TEXT, true);
        btn.setText(btn.getText() + " ");
        btn.setEllipsize(null);
        btn.setBackground(act.round(Main.BTN, 16));
        btn.setPadding((int) (14 * act.s), (int) (8 * act.s), (int) (14 * act.s), (int) (8 * act.s));
        b.addView(btn);
        View.OnClickListener go = new View.OnClickListener() { public void onClick(View v) { act.settingsSub = null; act.showSettings(Main.C_STYLE); } };
        btn.setOnClickListener(go);
        b.setOnClickListener(go);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = (int) (4 * act.s);
        body.addView(b, lp);
    }

    String appLabel(String key, String def) {
        String c = act.prefs.getString(key, null);
        return c == null ? def : act.labelOf(c);
    }

    Runnable edit(final String key, final String title, final String def) {
        return new Runnable() { public void run() { act.editText(key, title, def); } };
    }

    // ── categorías ──

    void catVehicle(LinearLayout body) {
        LinearLayout dr = section(body, "Conductor");
        row(dr, "Tu nombre", "Aparece en el saludo de la pantalla de inicio", act.prefs.getString("user_name", ""), edit("user_name", "Tu nombre", ""));
        // Datos del vehículo: los escribe el usuario (el OBD2 no los entrega)
        LinearLayout c = section(body, "Datos del vehículo");
        note(c, "Los escribes tú: el escáner OBD2 no los entrega");
        row(c, "Nombre del vehículo", null, act.prefs.getString("car_name", "Mi vehículo"), edit("car_name", "Nombre del vehículo", "Mi vehículo"));
        row(c, "Etiqueta", "Versión o placa. Déjala vacía para ocultarla", act.prefs.getString("car_tag", ""), edit("car_tag", "Etiqueta (vacío para ocultarla)", ""));
        row(c, "Marca", null, act.prefs.getString("car_brand", ""), edit("car_brand", "Marca", ""));
        row(c, "Modelo o línea", null, act.prefs.getString("car_model", ""), edit("car_model", "Modelo o línea", ""));
        row(c, "Año", null, act.prefs.getString("car_year", ""), edit("car_year", "Año", ""));
        row(c, "Placa", null, act.prefs.getString("car_plate", ""), edit("car_plate", "Placa", ""));
        row(c, "Color", null, act.prefs.getString("car_color", ""), edit("car_color", "Color", ""));
        final String[] fuels = {"Sin elegir", "Gasolina", "Diésel", "Gas natural (GNV)", "Gas propano (GLP)", "Flex o etanol", "Híbrido", "Eléctrico"};
        choice(c, "Combustible", null, fuels, Math.max(0, Math.min(fuels.length - 1, act.prefs.getInt("car_fuel", 0))), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putInt("car_fuel", i).apply(); act.showSettings(act.settingsCat);
        }});
        row(c, "Cilindraje (cc)", null, act.prefs.getString("car_cc", ""), edit("car_cc", "Cilindraje (cc)", ""));
        row(c, "Capacidad del tanque (litros)", "Con el nivel que lee el OBD2 calcula cuántos litros quedan", act.prefs.getString("car_tank", ""), edit("car_tank", "Capacidad del tanque (litros)", ""));
        row(c, "VIN (número de chasis)", "Si el escáner lo lee, aparece abajo en «Datos leídos por OBD2»", act.prefs.getString("car_vin", ""), edit("car_vin", "VIN (número de chasis)", ""));
        row(c, "Kilometraje y mantenimientos", "El kilometraje del tablero, el aceite, el SOAT y la revisión técnica están en Mantenimientos", null,
            new Runnable() { public void run() { act.showSettings(Main.C_MAINT); } });
        obdData(body);
        // Seguridad vial: sueño del conductor con la cámara frontal
        final Somnolencia sn = act.somnolencia;
        LinearLayout sv = section(body, "Seguridad vial");
        toggle(sv, "Vigilar el sueño del conductor", sn.hasCamera()
                ? "Con la cámara frontal: si los ojos se cierran mucho rato, pide detenerse a descansar o cambiar de conductor. Se analiza en la pantalla, sin internet, y no se guarda ninguna imagen"
                : "Necesita una cámara frontal y esta pantalla no tiene",
            sn.enabled(), new Main.IntCb() { public void on(int i) { sn.setEnabled(i == 1); act.showSettings(act.settingsCat); } });
        if (sn.enabled()) {
            row(sv, "Estado", "Solo vigila con el vehículo encendido y mientras se ve iGARAGE (Android no deja usar la cámara a las apps de atrás)", sn.status, null);
            row(sv, "Cambiar de conductor", "Vuelve a aprender cómo se ven los ojos abiertos de quien maneja", null,
                new Runnable() { public void run() { sn.recalibrate(); act.toast("Mira al frente unos segundos"); } });
        }
        row(sv, "Probar la alerta", "Muestra el aviso de sueño tal como sale al manejar", null,
            new Runnable() { public void run() { act.closeSettings(); sn.showAlert(null); } });
        // Macro de encendido: el cable de energía dice si el vehículo está encendido
        final Encendido en = act.encendido;
        LinearLayout ig = section(body, "Encendido del vehículo");
        toggle(ig, "Leer el encendido por el cable de energía", "Con energía = vehículo encendido; sin energía = apagado. Al encender saluda, muestra la bienvenida y abre la app de inicio; al apagar pausa la música",
            en.enabled(), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("ign_power", i == 1).apply(); act.somnolencia.update(); act.showSettings(act.settingsCat);
            }});
        if (en.enabled()) {
            row(ig, "Ahora", null, en.stateLabel(), null);
            toggle(ig, "Avisar con voz", "Dice «Vehículo encendido» y «Vehículo apagado»", en.voiceOn(), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("ign_voice", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
            toggle(ig, "Pausar la música al apagar", null, en.pauseOn(), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("ign_pause", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
        }
        LinearLayout f = section(body, "Foto");
        row(f, "Foto del vehículo", "Se usa tal cual; si quieres, le puedes quitar el fondo", CarPhoto.load(act) != null ? "Configurada" : "Sin foto",
            new Runnable() { public void run() { act.photoMenu(); } });
        LinearLayout un = section(body, "Unidades");
        String su = act.prefs.getString("speed_unit", "auto");
        segmented(un, "Velocidad", "Automático: mph en EE. UU. y Reino Unido", new String[]{"Auto", "km/h", "mph"}, "kmh".equals(su) ? 1 : "mph".equals(su) ? 2 : 0,
            new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("speed_unit", i == 1 ? "kmh" : i == 2 ? "mph" : "auto").apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        // #87 (RGalindo2004): unidad del tablero para el aceite y los mantenimientos, aparte de la velocidad
        String mu = act.prefs.getString("maint_unit", "same");
        segmented(un, "Mantenimientos", "La de tu tablero, para el aceite y los mantenimientos (p. ej. un carro importado que marca millas)",
            new String[]{"Como la velocidad", "km", "mi"}, "km".equals(mu) ? 1 : "mi".equals(mu) ? 2 : 0,
            new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("maint_unit", i == 1 ? "km" : i == 2 ? "mi" : "same").apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        final String unitLbl = act.tarjetas.useMph() ? " mph" : " km/h";
        String[] offLbl = new String[Main.SPEED_OFFSETS.length];
        for (int i = 0; i < offLbl.length; i++)
            offLbl[i] = i == 0 ? I18n.t("Ninguna") : Main.SPEED_OFFSETS[i].endsWith("%") ? Main.SPEED_OFFSETS[i].replace("%", " %") : Main.SPEED_OFFSETS[i] + unitLbl;
        choice(un, "Corrección del velocímetro", "Suma o resta a la velocidad del GPS para que coincida con el tablero de tu carro",
            offLbl, Math.max(0, java.util.Arrays.asList(Main.SPEED_OFFSETS).indexOf(act.prefs.getString("speed_offset", "0"))), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("speed_offset", Main.SPEED_OFFSETS[i]).apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        // Equipo: marca de la pantalla. Automático detecta FYT (com.syu.ms); con FYT se ofrecen las luces y los datos del carro
        LinearLayout eq = section(body, "Equipo");
        final String[] hws = {"auto", "generic", "fyt"};
        boolean det = Fyt.detect(act);
        String detTxt = det ? I18n.t("Detectada:") + " FYT" + (Fyt.platform().length() > 0 ? " · " + Fyt.platform() : "")
                : I18n.t("No se detectó una marca con funciones propias");
        segmented(eq, "Marca de la pantalla", detTxt, new String[]{"Auto", "Genérica", "FYT"},
            Math.max(0, java.util.Arrays.asList(hws).indexOf(act.prefs.getString("hw", "generic"))), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("hw", hws[i]).apply();
                act.stopFyt(); act.startFyt();
                act.applyThemeNow(); act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);   // «Sistema» pasa a seguir (o no) las luces
            }});
        if (act.fytOn()) {
            toggle(eq, "Datos del carro", "Elige qué datos del carro se ven arriba, junto al Wi-Fi",
                act.prefs.getBoolean("fyt_data", false), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("fyt_data", i == 1).apply();
                    if (i == 1) act.startFyt(); else act.stopFyt();
                    act.rebuild(); act.showSettings(act.settingsCat);
                }});
            if (act.prefs.getBoolean("fyt_data", false)) {
                toggle(eq, "Tensión de la batería", "Medida por la pantalla; no necesita la caja CAN",
                    act.prefs.getBoolean("fyt_volt", false), new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putBoolean("fyt_volt", i == 1).apply(); act.updateCarData(); act.showSettings(act.settingsCat);
                    }});
                toggle(eq, "Temperatura exterior", "Del sensor del carro; necesita la caja CAN",
                    act.prefs.getBoolean("fyt_temp", false), new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putBoolean("fyt_temp", i == 1).apply(); act.updateCarData(); act.showSettings(act.settingsCat);
                    }});
            }
            if (act.fyt != null) {
                String now = act.carDataText(true);
                row(eq, "Lectura actual", I18n.t("Servicio com.syu.ms:") + " " + I18n.t(act.fyt.state)
                        + (act.fyt.canType > 0 ? " · CAN " + act.fyt.canType : act.fyt.canType == 0 ? " · " + I18n.t("sin caja CAN") : ""),
                    now.length() > 0 ? now : I18n.t("Esperando datos"), new Runnable() { public void run() { act.showSettings(act.settingsCat); } });
            }
            int l = Fyt.lights(act);
            row(eq, "Luces del carro", "Para seguirlas, elige Apariencia → Tema → Modo → Sistema",
                l < 0 ? I18n.t("Sin datos") : I18n.t(l == 1 ? "Encendidas" : "Apagadas"), new Runnable() { public void run() { act.showSettings(Main.C_LOOK); } });
        }
        // 2.26: escáner OBD-II (motor del PR #42 de Jaacern). Apagado por defecto: sin él, nada cambia en el inicio
        LinearLayout ob = section(body, "Escáner OBD-II");
        row(ob, "Guía del escáner", "Qué comprar, cómo conectarlo y qué significa cada cosa · sin internet", null, act.escaner.obdGo("obd_guide"));
        toggle(ob, "Monitor del motor", "Con un escáner ELM327 por Wi-Fi o Bluetooth: temperatura, batería, alertas por voz y códigos de falla",
            act.escaner.obdOn(), new Main.IntCb() { public void on(int i) { if (i == 1) act.escaner.obdDialogs().turnOn(); else act.escaner.obdDialogs().turnOff(); }});
        if (act.escaner.obdOn()) {
            row(ob, "Escáner OBD-II", ObdDialogs.deviceName(act) + " · " + act.escaner.obdStateText(), null, act.escaner.obdGo("obd"));
            row(ob, "Abrir el panel del vehículo", "También con la pestaña del borde o con un botón de la barra", null,
                new Runnable() { public void run() { act.escaner.openVehiclePanel(); } });
        }
        LinearLayout mt = section(body, "Mantenimientos");
        row(mt, "Aceite, filtros, SOAT y más", "Ahora están en su propia sección", null, new Runnable() { public void run() { act.showSettings(Main.C_MAINT); } });
    }

    /** Mantenimientos (2.20): el kilometraje, el aceite de siempre (sin perder lo configurado) y los demás. */
    /** Línea de ayuda dentro de una tarjeta de Ajustes. */
    void note(LinearLayout card, String text) {
        TextView t = act.tv(I18n.t(text), 13, Main.MUTED, false);
        t.setPadding(0, (int) (10 * act.s), 0, (int) (2 * act.s));
        card.addView(t);
    }

    /**
     * Datos leídos por OBD2: lo que el escáner ELM327 entrega solo, sin escribir nada. Se ven siempre, con «—»
     * mientras no haya lectura, para que se sepa qué datos llegan por el escáner.
     */
    void obdData(LinearLayout body) {
        LinearLayout o = section(body, "Datos leídos por OBD2");
        final boolean on = act.escaner.obdOn();
        note(o, on ? "Llegan solos del escáner. Se actualizan al volver a abrir esta pantalla"
                : "Llegan solos con un escáner ELM327 por Wi-Fi o Bluetooth. Actívalo abajo, en «Escáner OBD-II»");
        row(o, "Conexión", on ? ObdDialogs.deviceName(act) : null, on ? act.escaner.obdStateText() : I18n.t("Apagado"),
            on ? new Runnable() { public void run() { act.escaner.openVehiclePanel(); } } : new Runnable() { public void run() { act.escaner.obdDialogs().turnOn(); } });
        row(o, "VIN", "Número de chasis (no todos los vehículos lo entregan)", Obd.vin != null && Obd.vin.length() > 0 ? Obd.vin : "—", null);
        row(o, "Norma OBD", null, extra(0x1C), null);
        row(o, "Tipo de combustible", null, fuelType(), null);
        row(o, "Odómetro", "Pocos vehículos lo entregan (sobre todo desde 2019)", sensor(Obd.ODO), null);
        String fuel = sensor(Obd.FUEL);
        try {
            float tank = Float.parseFloat(act.prefs.getString("car_tank", "").replace(',', '.'));
            if (Obd.FUEL.has() && tank > 0) fuel += " · ≈ " + Math.round(tank * Obd.FUEL.value / 100f) + " L";
        } catch (Throwable ignored) { }
        row(o, "Nivel de combustible", null, fuel, null);
        row(o, "Batería", null, sensor(Obd.VOLT), null);
        row(o, "Refrigerante", null, sensor(Obd.COOLANT), null);
        row(o, "Aceite del motor", null, sensor(Obd.OILT), null);
        row(o, "Temperatura exterior", null, sensor(Obd.AMBIENT), null);
        row(o, "RPM", null, sensor(Obd.RPM), null);
        row(o, "Velocidad", null, sensor(Obd.SPEED), null);
        row(o, "Consumo", "Calculado con los datos del motor", sensor(Obd.CONSUMPTION), null);
        boolean live = on && Obd.status == Obd.LIVE;
        row(o, "Luz del motor", null, !live ? "—" : I18n.t(Obd.mil ? "Encendida" : "Apagada"), null);
        int n = Obd.dtcs.size(), p = Obd.pending.size();
        row(o, "Códigos de falla", null, !live ? "—" : n + p == 0 ? I18n.t("Ninguno") : n + " · " + I18n.t("pendientes") + " " + p, null);
        row(o, "Distancia desde borrar códigos", null, sensor(Obd.CLEAR_DIST), null);
    }

    private static String sensor(Obd.Sensor s) {
        if (!s.has()) return "—";
        return s.text() + (s.unit.length() > 0 ? " " + s.unit : "");
    }

    private static String extra(int pid) {
        byte[] b;
        synchronized (Obd.extra) { b = Obd.extra.get(pid); }
        if (b == null) return "—";
        try { return Scan.value(pid, b); } catch (Throwable e) { return "—"; }
    }

    /** PID 51 (SAE J1979). */
    private static String fuelType() {
        byte[] b;
        synchronized (Obd.extra) { b = Obd.extra.get(0x51); }
        if (b == null || b.length == 0) return "—";
        int a = b[0] & 0xFF;
        String[] t = {"—", "Gasolina", "Metanol", "Etanol", "Diésel", "Gas propano (GLP)", "Gas natural (GNV)", "Propano", "Eléctrico",
            "Bicombustible gasolina", "Bicombustible metanol", "Bicombustible etanol", "Bicombustible GLP", "Bicombustible GNV", "Bicombustible propano",
            "Bicombustible eléctrico", "Bicombustible eléctrico y combustión", "Híbrido gasolina", "Híbrido etanol", "Híbrido diésel", "Híbrido eléctrico",
            "Híbrido eléctrico y combustión", "Híbrido regenerativo", "Bicombustible diésel"};
        return a < t.length ? I18n.t(t[a]) : I18n.t("tipo") + " " + a;
    }

    void catMaint(LinearLayout body) {
        LinearLayout k = section(body, "Kilometraje");
        if (act.prefs.contains("odo_base_km"))
            rowIc(k, "speed", "Kilometraje actual", "Estimado con el GPS. Corrígelo con el del tablero cuando quieras", "≈ " + act.aceite.fmtDist(act.aceite.odoKm()),
                new Runnable() { public void run() { act.aceite.askOdo(null); } });
        else
            rowIc(k, "speed", "Kilometraje del tablero", "Escríbelo una vez y iGARAGE le suma lo que recorras con el GPS", I18n.t("Configurar"),
                new Runnable() { public void run() { act.aceite.askOilUnit(new Runnable() { public void run() { act.aceite.askOdo(null); } }); } });
        LinearLayout o = section(body, "Cambio de aceite");
        toggle(o, "Recordatorio de cambio de aceite", "Avisa cuando toca el cambio", act.aceite.oilOn(), new Main.IntCb() { public void on(int i) {
            if (i == 1 && !act.prefs.contains("odo_base_km")) { act.aceite.oilSetup(); return; }
            act.prefs.edit().putBoolean("oil_on", i == 1).apply(); act.aceite.updateOilBadge(); act.showSettings(act.settingsCat);
        }});
        if (act.aceite.oilOn()) {
            row(o, "Cada cuánto", null, act.aceite.fmtDist(act.prefs.getFloat("oil_interval_km", 5000)), new Runnable() { public void run() { act.aceite.askInterval(null); } });
            row(o, "Último cambio", "Kilometraje del tablero cuando se hizo", act.aceite.fmtDist(act.prefs.getFloat("oil_last_km", 0)), new Runnable() { public void run() { act.aceite.askLast(null); } });
            row(o, "Próximo cambio", null, act.aceite.fmtDist(act.aceite.oilNextKm()), new Runnable() { public void run() { act.aceite.oilMenu(); } });
            row(o, "Ya hice el cambio de aceite", null, null, new Runnable() { public void run() { act.aceite.oilDone(); } });
        }
        addIcon(o, 0, "oil_barrel");
        act.mant.maintSection(body);
        LinearLayout h = section(body, "En el inicio");
        if (act.carSpeed) {
            toggle(h, "Mantenimiento en el inicio", "Junto a la velocidad se ve el más próximo (el aceite u otro). Los avisos siguen saliendo aunque lo ocultes",
                act.prefs.getBoolean("oil_home", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("oil_home", i == 1).apply(); act.rebuild();
                }});
            dimLast(h, themeOff("oil_home"));
        } else
            row(h, "Mantenimiento en el inicio", "Se muestra junto a la velocidad: activa «Velocidad y servicio» en Pantalla de inicio", null,
                new Runnable() { public void run() { act.showSettings(Main.C_HOME); } });
    }

    /** Ícono al comienzo de la fila «n» de una tarjeta de Ajustes (las filas van separadas por líneas). */
    void addIcon(LinearLayout card, int rowIndex, String ic) {
        try {
            int seen = -1;
            for (int i = 0; i < card.getChildCount(); i++) {
                View v = card.getChildAt(i);
                if (!(v instanceof LinearLayout)) continue;
                if (++seen != rowIndex) continue;
                ImageView iv = act.icon(ic, 22);
                iv.setColorFilter(Main.RED);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (22 * act.s), (int) (22 * act.s));
                lp.rightMargin = (int) (14 * act.s);
                ((LinearLayout) v).addView(iv, 0, lp);
                return;
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    void rowIc(LinearLayout card, String ic, String title, String sub, String value, Runnable onClick) {
        int before = 0;
        for (int i = 0; i < card.getChildCount(); i++) if (card.getChildAt(i) instanceof LinearLayout) before++;
        row(card, title, sub, value, onClick);
        addIcon(card, before, ic);
    }

    void catLook(LinearLayout body) {
        LinearLayout c = section(body, "Tema");
        String t = act.prefs.getString("theme", "dark");
        final String[] themes = {"dark", "light", "auto", "system"};
        final boolean fy = act.fytOn();
        segmented(c, "Modo", fy ? "Auto: por horario. Sistema: sigue las luces del carro (pantalla FYT)"
                : "Auto: por horario. Sistema: sigue el modo oscuro de la pantalla (algunas lo cambian al encender las luces)",
            new String[]{"Oscuro", "Claro", "Auto", "Sistema"},
            Math.max(0, java.util.Arrays.asList(themes).indexOf(t)), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("theme", themes[i]).apply();
                act.applyThemeNow(); act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        if ("auto".equals(t)) {
            final boolean sunOn = act.prefs.getBoolean("auto_sun", false);
            final boolean brOn = act.prefs.getBoolean("auto_bright", false);
            choice(c, "Horario", "Amanecer y atardecer: se calcula con el GPS, sin internet. Brillo: para pantallas que bajan el brillo al encender las luces",
                new String[]{"Horas fijas", "Amanecer y atardecer", "Brillo de la pantalla"},
                brOn ? 2 : sunOn ? 1 : 0, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("auto_sun", i == 1).putBoolean("auto_bright", i == 2).apply();
                    act.brightDark = null;
                    act.applyThemeNow(); act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);
                }});
            int[] sun = act.sunToday();
            final int bright = brOn ? act.brightnessPct() : -1;
            if (brOn && bright >= 0) {
                row(c, "Brillo actual", "Prende y apaga las luces del carro para ver cuánto cambia", bright + " %", null);
                final int[] lv = {10, 15, 20, 25, 30, 35, 40, 45, 50, 60, 70, 80, 90};
                String[] lo = new String[lv.length];
                int cur = act.prefs.getInt("bright_dark", 40), sel = 6;
                for (int i = 0; i < lv.length; i++) { lo[i] = lv[i] + " %"; if (lv[i] == cur) sel = i; }
                choice(c, "Oscuro con brillo menor a", "Elige un nivel entre el brillo de día y el de noche", lo, sel, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("bright_dark", lv[i]).apply();
                    act.brightDark = null;
                    act.applyThemeNow(); act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);
                }});
            } else if (!brOn && sunOn && sun != null) {
                row(c, "Hoy", I18n.t("Amanecer") + " " + act.fmtMinutes(sun[0]) + " · " + I18n.t("Atardecer") + " " + act.fmtMinutes(sun[1])
                    + " · " + I18n.t("oscuro desde el atardecer hasta el amanecer"), null, null);
            } else {
                if (brOn) row(c, "Esta pantalla no informa su brillo", "Mientras tanto usa las horas fijas", "", null);
                else if (sunOn) row(c, "Esperando la ubicación del GPS", "Mientras tanto usa las horas fijas", "", null);
                row(c, "Oscuro desde", null, act.fmtMinutes(act.prefs.getInt("dark_start", 18 * 60)), new Runnable() { public void run() {
                    act.askDarkTime("dark_start", 18 * 60, "Oscuro desde");
                }});
                row(c, "Claro desde", null, act.fmtMinutes(act.prefs.getInt("dark_end", 6 * 60)), new Runnable() { public void run() {
                    act.askDarkTime("dark_end", 6 * 60, "Claro desde");
                }});
            }
        }
        // Espera antes de cambiar de tema, en cada sentido (por defecto sin espera, como siempre)
        // primero solo el interruptor; las dos esperas aparecen al activarlo (menos cosas para quien no lo usa)
        if ("auto".equals(t) || "system".equals(t)) {
            final boolean dOn = act.themeDelayOn();
            toggle(c, "Espera para cambiar de tema", "Evita cambios de golpe, p. ej. al apagar el carro de noche",
                dOn, new Main.IntCb() { public void on(int i) {
                    SharedPreferences.Editor e = act.prefs.edit().putBoolean("theme_delay_on", i == 1);
                    // al activarla por primera vez: 5 s para volver a claro, el caso típico
                    if (i == 1 && act.prefs.getInt("theme_delay_dark", 0) <= 0 && act.prefs.getInt("theme_delay_light", 0) <= 0)
                        e.putInt("theme_delay_light", 5);
                    e.apply();
                    act.applyThemeNow(); act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);
                }});
        }
        if (("auto".equals(t) || "system".equals(t)) && act.themeDelayOn()) {
            final int dd = act.prefs.getInt("theme_delay_dark", 0), dl = act.prefs.getInt("theme_delay_light", 0);
            int sd = 0, sl = 0;
            for (int i = 0; i < Main.THEME_DELAYS.length; i++) { if (Main.THEME_DELAYS[i] == dd) sd = i; if (Main.THEME_DELAYS[i] == dl) sl = i; }
            choice(c, "Espera para pasar a oscuro", "Cuánto debe durar el cambio (luces encendidas, poco brillo…) antes de oscurecer",
                Main.THEME_DELAY_LBL, sd, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("theme_delay_dark", Main.THEME_DELAYS[i]).apply();
                    act.showSettings(act.settingsCat);
                }});
            choice(c, "Espera para pasar a claro", "Útil si al apagar el carro de noche se apagan las luces y la pantalla pasa a claro de golpe",
                Main.THEME_DELAY_LBL, sl, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("theme_delay_light", Main.THEME_DELAYS[i]).apply();
                    act.showSettings(act.settingsCat);
                }});
        }
        LinearLayout a = section(body, "Color de acento");
        LinearLayout r = rowBase(a, "Color", "Botones, anillo del reproductor, ruta y etiquetas");
        LinearLayout dots = new LinearLayout(act);
        int cur = act.prefs.getInt("accent", 0xFF2F7CF6);
        for (int i = 0; i < Main.ACCENT_COLORS.length; i++) {
            final int col = Main.ACCENT_COLORS[i];
            View d = new View(act);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(col);
            if (col == cur) g.setStroke((int) (3 * act.s), Main.TEXT);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (28 * act.s), (int) (28 * act.s));
            lp.leftMargin = (int) (8 * act.s);
            dots.addView(d, lp);
            d.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                act.prefs.edit().putInt("accent", col).apply(); act.applyAccent(); act.rebuild();
            }});
        }
        r.addView(dots);
        String paint = PaintColors.nameOf(cur);
        row(a, "Colores de pintura", "Más de 150 colores de carro, con su código", paint != null ? paint : "", new Runnable() { public void run() { paintDialog(); } });
        LinearLayout tx = section(body, "Texto");
        segmented(tx, "Tamaño de la letra", "Para leer mejor de lejos o que quepa más", new String[]{"S", "M", "L", "XL"}, act.prefs.getInt("font_size", 1), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putInt("font_size", i).apply(); act.rebuild(); act.showSettings(act.settingsCat);
        }});
    }

    /** Lista de colores de pintura (PaintColors) con su muestra; los títulos de grupo no se pueden tocar. */
    void paintDialog() {
        final String[][] L = PaintColors.LIST;
        final int cur = act.prefs.getInt("accent", 0xFF2F7CF6);
        new TB(act, Main.dlg())
            .setTitle("Colores de pintura")
            .setAdapter(new BaseAdapter() {
                public int getCount() { return L.length; }
                public Object getItem(int p) { return L[p]; }
                public long getItemId(int p) { return p; }
                @Override public boolean areAllItemsEnabled() { return false; }
                @Override public boolean isEnabled(int p) { return L[p][2] != null; }
                public View getView(int p, View cv, ViewGroup parent) {
                    int pad = (int) (12 * act.s);
                    if (L[p][2] == null) {
                        TextView h = act.tv(I18n.t(L[p][1]).toUpperCase(), 13, Main.MUTED, true);
                        h.setPadding(pad * 2, pad * 2, pad, pad / 2);
                        return h;
                    }
                    LinearLayout row = new LinearLayout(act);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(pad * 2, pad, pad, pad);
                    View dot = new View(act);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(PaintColors.color(L[p]));
                    g.setStroke((int) (PaintColors.color(L[p]) == cur ? 3 * act.s : 1 * act.s), PaintColors.color(L[p]) == cur ? Main.TEXT : 0x55FFFFFF);
                    dot.setBackground(g);
                    row.addView(dot, new LinearLayout.LayoutParams((int) (28 * act.s), (int) (28 * act.s)));
                    TextView code = act.tv(L[p][0], 15, Main.MUTED, true);
                    code.setPadding(pad, 0, 0, 0);
                    row.addView(code, new LinearLayout.LayoutParams((int) (52 * act.s), ViewGroup.LayoutParams.WRAP_CONTENT));
                    row.addView(act.tv(L[p][1], 16, Main.TEXT, false));
                    return row;
                }
            }, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (L[w][2] == null) return;
                act.prefs.edit().putInt("accent", PaintColors.color(L[w])).apply();
                act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);
            }})
            .show();
    }

    /** Íconos de la barra y pack de íconos. Desde la 2.42 están en Barra de apps (antes en Apariencia). */
    void secIcons(LinearLayout body) {
        LinearLayout ic = section(body, "Íconos");
        boolean appStyle = "apps".equals(act.prefs.getString("dock_style", "circle"));
        segmented(ic, "Íconos de la barra", "Apps: el ícono de la app que abre cada botón (radio, cámara…)", new String[]{"iGARAGE", "Apps"}, appStyle ? 1 : 0, new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putString("dock_style", i == 1 ? "apps" : "circle").apply(); act.rebuild(); act.showSettings(act.settingsCat);
        }});
        final List<String[]> packs = IconPack.installed(act);
        String curPack = act.prefs.getString("icon_pack", "");
        String curLabel = I18n.t("Ninguno");
        for (String[] pk : packs) if (pk[0].equals(curPack)) curLabel = pk[1];
        row(ic, "Pack de íconos", packs.isEmpty() ? "Instala uno (los de Nova o ADW sirven) y elígelo aquí" : "Cambia los íconos de la barra y del cajón de apps",
            curLabel, new Runnable() { public void run() {
                if (packs.isEmpty()) { act.toast("No hay packs de íconos instalados"); return; }
                String[] names = new String[packs.size() + 1];
                names[0] = I18n.t("Ninguno (íconos de siempre)");
                int sel = 0;
                String cp = act.prefs.getString("icon_pack", "");
                for (int i = 0; i < packs.size(); i++) { names[i + 1] = packs.get(i)[1]; if (packs.get(i)[0].equals(cp)) sel = i + 1; }
                new TB(act, Main.dlg()).raw()
                    .setTitle(I18n.t("Pack de íconos"))
                    .setSingleChoiceItems(names, sel, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        if (w == 0) act.prefs.edit().remove("icon_pack").apply();
                        else {
                            String pk = packs.get(w - 1)[0];
                            IconPack ip = IconPack.get(act, pk);
                            if (ip == null) { act.toast("Ese pack no trae la lista de íconos (appfilter)"); return; }
                            act.prefs.edit().putString("icon_pack", pk).apply();
                            if (!"apps".equals(act.prefs.getString("dock_style", "circle"))) act.prefs.edit().putString("dock_style", "apps").apply();
                            act.toast(I18n.t("Pack listo: {} íconos").replace("{}", String.valueOf(ip.size())));
                        }
                        act.rebuild(); act.showSettings(act.settingsCat);
                    }})
                    .show();
            }});
    }

    /** Pantalla de inicio: qué tarjetas se ven, la barra de arriba y el diseño. Con un tema premium, lo que el tema no
     *  usa sale atenuado y dice por qué (2.42, Bloque 28). El mapa pasó a Mapa y clima; el reposo y la pantalla
     *  completa, a Sistema; los ajustes propios del tema, a Personalización. */
    void catHome(LinearLayout body) {
        themeBanner(body);
        // YouTube dentro de iGARAGE: en el lugar del mapa, a pantalla partida con el mapa, o completa
        LinearLayout yt = section(body, "YouTube");
        choice(yt, "Al abrir YouTube", "En el lugar del mapa, mapa y YouTube a la vez, pantalla completa o la app. Con el carro en movimiento el video se pausa",
            YouTubePanel.WHERE_LABELS, Math.max(0, java.util.Arrays.asList(YouTubePanel.WHERE).indexOf(act.prefs.getString("yt_where", "ask"))),
            new Main.IntCb() { public void on(int i) { act.prefs.edit().putString("yt_where", YouTubePanel.WHERE[i]).apply(); act.showSettings(act.settingsCat); } });
        if (act.boxW > 0 && Main.canVertical(act.boxW, act.boxH)) {
            // Solo en pantallas casi cuadradas o verticales (en las horizontales no tiene sentido).
            final String[] lk = {"auto", "horizontal", "vertical"};
            LinearLayout ds = section(body, "Diseño");
            segmented(ds, "Diseño de la pantalla", "Automático: según la forma de la pantalla. Elige Vertical si tu pantalla es vertical y se ve chica en el medio",
                new String[]{"Automático", "Horizontal", "Vertical"},
                Math.max(0, java.util.Arrays.asList(lk).indexOf(act.prefs.getString("layout_mode", "auto"))), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putString("layout_mode", lk[i]).apply(); act.rebuild();
                }});
        }
        final String tid = themeId();
        LinearLayout lay = section(body, "Tarjetas");
        // una sola fila para el lado del reproductor: el del diseño clásico o el propio de Premium Cards y Sport Cockpit
        final String psKey = Cockpit.ID.equals(tid) ? "ck_player" : Prem.cardsId(tid) ? "cards_player" : "player_side";
        boolean psLeft = "left".equals(act.prefs.getString(psKey, "player_side".equals(psKey) ? "right" : "left"));
        segmented(lay, "Reproductor de música", Cockpit.ID.equals(tid) ? "Los mantenimientos van del otro lado." : "Ponlo del lado del conductor para tenerlo a la mano",
            new String[]{"Izquierda", "Derecha"}, psLeft ? 0 : 1, new Main.IntCb() { public void on(int i) {
                // botones en el orden de la pantalla: izquierda, derecha
                act.prefs.edit().putString(psKey, i == 0 ? "left" : "right").apply(); act.rebuild();
            }});
        dimLast(lay, themeOff("player_side"));
        toggle(lay, "Tarjeta del reproductor", "Si la ocultas, el mapa gana espacio", act.showPlayer, new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putBoolean("show_player", i == 1).apply(); act.rebuild();
        }});
        dimLast(lay, themeOff("show_player"));
        toggle(lay, "Tarjeta del vehículo", "Si la ocultas, la velocidad pasa arriba y el mapa y el reproductor ganan espacio", act.showCar, new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putBoolean("show_car", i == 1).apply(); act.rebuild();
        }});
        dimLast(lay, themeOff("show_car"));
        toggle(lay, "Velocidad y servicio", "En la tarjeta del vehículo (o arriba si la ocultas). Apágalo si tu carro o pantalla no tiene GPS: la foto ocupa ese espacio",
            act.carSpeed, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("car_speed", i == 1).apply(); act.rebuild();
            }});
        // con un tema premium el velocímetro no depende de la tarjeta del vehículo del diseño clásico
        if (act.carSpeed && (act.showCar || tid != null)) {
            segmented(lay, "Velocímetro", "En la tarjeta del vehículo. Toma el color de acento", new String[]{"Digital", "Analógico", "Mixto"},
                act.prefs.getInt("speedo", 0), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("speedo", i).apply(); act.rebuild();
                }});
            dimLast(lay, themeOff("speedo"));
        }
        // solo donde hay dónde dibujarlas: velocímetro analógico o mixto, Faro y Carbono (el digital de los demás
        // temas no tiene espacio libre al lado del número)
        if (act.carSpeed && (act.carGauge != null || act.mapGauge != null || act.faroGauge != null || act.carbRpm != null || act.ckGauge != null))
            toggle(lay, "Revoluciones junto al velocímetro", "Un cuentarrevoluciones chico al lado, con las RPM del escáner OBD (solo mientras está conectado)",
                act.prefs.getBoolean("speedo_rpm", false), new Main.IntCb() { public void on(int i) {
                    // rebuild() vuelve a dibujar Ajustes con el interruptor en su nuevo estado (antes solo se guardaba y el
                    // interruptor no cambiaba hasta salir y volver)
                    act.prefs.edit().putBoolean("speedo_rpm", i == 1).apply(); act.rebuild();
                }});
        LinearLayout top = section(body, "Barra de arriba");
        toggle(top, "Íconos de Wi-Fi y Bluetooth", "Arriba, junto al clima. Toca para encender o apagar; déjalo presionado para abrir sus ajustes",
            act.prefs.getBoolean("status_icons", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("status_icons", i == 1).apply(); act.rebuild();
            }});
        String ck = act.prefs.getString("clock", "auto");
        segmented(top, "Formato de hora", null, new String[]{"Auto", "12 h", "24 h"}, "12".equals(ck) ? 1 : "24".equals(ck) ? 2 : 0,
            new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("clock", i == 1 ? "12" : i == 2 ? "24" : "auto").apply(); act.updateClock(); act.showSettings(act.settingsCat);
            }});
    }

    /** Pantalla en reposo (2.22). Desde la 2.42 está en Sistema. */
    void secIdle(LinearLayout body) {
        // 2.22: pantalla en reposo (#27, #28), apagada por defecto
        LinearLayout idl = section(body, "Pantalla en reposo");
        final boolean idleOn = act.prefs.getBoolean("idle_on", false);
        toggle(idl, "Pantalla en reposo", "Si no tocas la pantalla un rato, se pone negra con la hora, la fecha y la velocidad. Un toque la quita",
            idleOn, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("idle_on", i == 1).apply(); act.idleReset(); act.showSettings(act.settingsCat);
            }});
        if (idleOn) {
            String[] mins = new String[Main.IDLE_MIN.length];
            int mSel = 1;
            for (int i = 0; i < Main.IDLE_MIN.length; i++) {
                mins[i] = I18n.t(Main.IDLE_MIN[i] == 1 ? "1 minuto" : Main.IDLE_MIN[i] + " minutos");
                if (Main.IDLE_MIN[i] == act.prefs.getInt("idle_min", 2)) mSel = i;
            }
            choice(idl, "Después de", "Tiempo sin tocar la pantalla", mins, mSel, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putInt("idle_min", Main.IDLE_MIN[i]).apply(); act.idleReset(); act.showSettings(act.settingsCat);
            }});
            choice(idl, "Velocidad", "Con el diseño de velocímetro que prefieras", new String[]{"Digital", "Analógico", "Mixto", "Sin velocidad"},
                act.prefs.getInt("idle_speed", act.prefs.getInt("speedo", 0)), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("idle_speed", i).apply(); act.showSettings(act.settingsCat);
                }});
            segmented(idl, "Tamaño", null, new String[]{"Normal", "Grande", "Muy grande"}, act.prefs.getInt("idle_size", 0), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putInt("idle_size", i).apply(); act.showSettings(act.settingsCat);
            }});
            choice(idl, "Color de la letra", null, new String[]{"Blanco", "Color de acento", "Gris suave", "Ámbar"},
                act.prefs.getInt("idle_color", 0), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("idle_color", i).apply(); act.showSettings(act.settingsCat);
                }});
            row(idl, "Ver ahora", "Toca la pantalla para volver", null, new Runnable() { public void run() { act.showIdle(); } });
        }
    }

    /** Ocultar la barra del sistema. Desde la 2.42 está en Sistema. */
    void secFullscreen(LinearLayout body) {
        if (Main.SDK >= 19) {
            LinearLayout scr = section(body, "Pantalla completa");
            toggle(scr, "Ocultar la barra del sistema", "Esconde también la barra de navegación de tu pantalla (abajo o al costado). Desliza desde el borde para verla un momento",
                act.prefs.getBoolean("hide_navbar", false), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("hide_navbar", i == 1).apply();
                    act.noImmersive = false; act.stormCount = 0;
                    act.immersive(); act.rebuild(); act.showSettings(act.settingsCat);
                }});
        }
    }

    /** Botones del mapa del inicio (conexión, navegador, velocímetro sobre el mapa). Desde la 2.42 están en Mapa y clima. */
    void secMapButtons(LinearLayout body) {
        LinearLayout mp = section(body, "Botones del mapa");
        final String[] connKeys = {"both", "aa", "cp", "none"};
        choice(mp, "Botones de conexión", "Con uno o ninguno, el clima ocupa el espacio libre del mapa",
            new String[]{"Android Auto y CarPlay", "Solo Android Auto", "Solo CarPlay", "Ninguno"},
            Math.max(0, java.util.Arrays.asList(connKeys).indexOf(act.prefs.getString("conn_buttons", "both"))), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("conn_buttons", connKeys[i]).apply(); act.rebuild();
            }});
        final int nbSize = act.prefs.getInt("nav_btn_size", 0);
        choice(mp, "Botón del navegador", "El botón redondo del mapa que abre tu app de navegación",
            new String[]{"Normal", "Grande", "Muy grande", "Oculto"}, nbSize, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putInt("nav_btn_size", i).apply(); act.rebuild();
            }});
        final String navOff = themeOff("nav_btn");
        dimLast(mp, navOff);
        if (nbSize != 3 && navOff == null) {
            final String[] sideKeys = {"auto", "left", "right"};
            segmented(mp, "Lado del botón del navegador", "Automático: del lado del reproductor (el del conductor)",
                new String[]{"Automático", "Izquierda", "Derecha"},
                Math.max(0, java.util.Arrays.asList(sideKeys).indexOf(act.prefs.getString("nav_btn_side", "auto"))), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putString("nav_btn_side", sideKeys[i]).apply(); act.rebuild();
                }});
        }
        final String mgOff = themeOff("map_gauge");
        if (act.carSpeed && !act.showCar) {
            final boolean mg = act.prefs.getBoolean("map_gauge", false);
            toggle(mp, "Velocímetro sobre el mapa", "Redondo, en una esquina del mapa (en vez de la velocidad de arriba)", mg, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("map_gauge", i == 1).apply(); act.rebuild();
            }});
            dimLast(mp, mgOff);
            if (mg && mgOff == null) {
                final String[] corners = {"auto", "tl", "tr", "bl", "br"};
                choice(mp, "Esquina del velocímetro", "Automático: arriba, en el lado contrario al botón del navegador",
                    new String[]{"Automático", "Arriba a la izquierda", "Arriba a la derecha", "Abajo a la izquierda", "Abajo a la derecha"},
                    Math.max(0, java.util.Arrays.asList(corners).indexOf(act.prefs.getString("map_gauge_corner", "auto"))), new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putString("map_gauge_corner", corners[i]).apply(); act.rebuild();
                    }});
                segmented(mp, "Tamaño del velocímetro", "En pantallas bajas se limita para no tapar el mapa", new String[]{"Pequeño", "Normal", "Grande"},
                    act.prefs.getInt("map_gauge_size", 1), new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putInt("map_gauge_size", i).apply(); act.rebuild();
                    }});
            }
        }
    }

    /** Lo propio del tema premium en uso (color del carro, intensidad del mapa), arriba en Personalización (2.42). */
    void secThemeOwn(LinearLayout body) {
        if (!act.auroraUi.premiumActive()) return;
        String pid = act.prefs.getString("premium_theme", Aurora.ID);
        if (Mirage.ID.equals(pid)) {
            // Mirage Glass (2.46): el fondo (también con un toque sostenido en un espacio libre del inicio) y el lado de
            // la ventana del celular
            LinearLayout pn = section(body, "Ajustes de " + Prem.name(pid));
            row(pn, "Fondo", "Detrás del vidrio. También tocando sostenido un espacio libre del inicio", I18n.t(Mirage.wallName(Mirage.wall())),
                new Runnable() { public void run() { act.mirageUi.mirageWallDialog(); } });
            segmented(pn, "Ventana del celular", "Sin celular conectado muestra el mapa en vivo", new String[]{"Izquierda", "Derecha"},
                Mirage.windowLeft() ? 0 : 1, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putString("mg_win", i == 1 ? "right" : "left").apply(); act.rebuild(); act.showSettings(act.settingsCat);
                }});
            return;
        }
        if (!(Faro.ID.equals(pid) || Carbono.ID.equals(pid) || Prem.cardsId(pid) || Cockpit.ID.equals(pid))) return;
        LinearLayout pn = section(body, "Ajustes de " + Prem.name(pid));
        if (Ix3.ID.equals(pid)) {
            row(pn, Ix3Panel.tr("Panel de viaje","Trip panel"),
                Ix3Panel.tr("Información superior y rutinas manuales de inicio y llegada","Top fields and manual trip routines"),
                Ix3Panel.tr("Configurar","Configure"), () -> Ix3Panel.open(act));
        }
        if (Carbono.ID.equals(pid)) {
            final String[] ccols = Carbono.CAR_COLORS;
            int cci = Math.max(0, java.util.Arrays.asList(ccols).indexOf(Carbono.car(act.prefs.getString("carb_car", "silver"))));
            choice(pn, "Color del carro", "El carro del tema Carbono, visto desde arriba. También se cambia con una presión larga sobre el carro.", Carbono.CAR_NAMES, cci, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("carb_car", ccols[i]).apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        }
        if (Faro.ID.equals(pid) || Carbono.ID.equals(pid) || Prem.cardsId(pid) || Cockpit.ID.equals(pid)) {
            if (Faro.ID.equals(pid)) {
            final String[] cols = Faro.CAR_COLORS;
            int ci = Math.max(0, java.util.Arrays.asList(cols).indexOf(Faro.car(act.prefs.getString("faro_car", "silver"))));
            choice(pn, "Color del carro", "El carro del tema Faro, visto desde arriba. También se cambia con una presión larga sobre el carro.", Faro.CAR_NAMES, ci, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("faro_car", cols[i]).apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
            }
            segmented(pn, "Intensidad del mapa", "Qué tan visible es el mapa sobre el fondo. Auto lo pone más fuerte en las pantallas sencillas de los radios y suave en las de alta gama. Súbela si al sol no se ve bien.",
                new String[]{"Auto", "Baja", "Media", "Alta"}, Math.max(-1, Math.min(2, act.prefs.getInt("faro_mapa", -1))) + 1, new Main.IntCb() { public void on(int i) {
                    if (i == 0) act.prefs.edit().remove("faro_mapa").apply(); else act.prefs.edit().putInt("faro_mapa", i - 1).apply();
                    act.rebuild(); act.showSettings(act.settingsCat);
                }});
        }
    }

    void catConnection(LinearLayout body) {
        LinearLayout c = section(body, "Celular");
        String chosen = act.prefs.getString("conn_app", null);
        row(c, "Cómo conectar el celular", "La app que se abre al conectar por USB", chosen != null ? act.labelOf(chosen) : "Preguntar",
            new Runnable() { public void run() { act.inicioPred.chooseConnection(null); } });
        row(c, "App de Android Auto", "Botón de la tarjeta central", appLabel("aa", "Automática"),
            new Runnable() { public void run() { act.inicioPred.pickFor("aa", "Android Auto"); } });
        row(c, "App de CarPlay", "Requiere pantalla con CarPlay o un adaptador", appLabel("carplay", act.carPlayApp() != null ? act.labelOf(act.carPlayApp()) : "Ninguna"),
            new Runnable() { public void run() { act.inicioPred.pickFor("carplay", "CarPlay"); } });
        // 2.44: la pantalla del celular por Wi-Fi con iGarage Connect (gratis, sobre cualquier tema)
        LinearLayout ph = section(body, "Pantalla del celular");
        toggle(ph, "Pantalla del celular", "Mira tu celular Android aquí con la app iGarage Connect, por Wi-Fi", act.celular.phoneOn(), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putBoolean("link_on", i == 1).apply(); act.celular.syncLink(); act.celular.attachPhone(); act.showSettings(Main.C_CONN);
        }});
        if (act.celular.phoneOn()) {
            row(ph, "Abrir el panel del celular", "También con la pestaña del borde o un botón «Celular» en la barra", null,
                new Runnable() { public void run() { act.celular.openPhonePanel(); } });
            toggle(ph, "Pestaña en el borde", "Del lado contrario al panel del vehículo", act.prefs.getBoolean("link_handle", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("link_handle", i == 1).apply(); act.celular.attachPhone(); act.showSettings(Main.C_CONN);
            }});
            toggle(ph, "Tarjetas junto al celular", "Clima, velocidad y accesos directos al lado del video", act.prefs.getBoolean("link_cards", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("link_cards", i == 1).apply(); act.celular.attachPhone(); act.showSettings(Main.C_CONN);
            }});
            if (act.clwBt || act.btMusicApp() != null)
                toggle(ph, "Pasar el sonido al Bluetooth", "Al conectar el celular abre un momento «Audio Bluetooth» para que el sonido salga por el carro", act.celular.linkBtOn(), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("link_bt_audio", i == 1).apply(); act.showSettings(Main.C_CONN);
                }});
            java.util.List<String> ips = Link.localIps();
            row(ph, "Dirección de esta pantalla", "Por si el celular no la encuentra solo: escríbela en iGarage Connect",
                ips.isEmpty() ? I18n.t("Sin red") : TextUtils.join(", ", ips), null);
            final int linked = LinkPair.count(act);
            if (linked > 0)
                row(ph, "Olvidar celulares vinculados", "Cada celular tendrá que volver a vincularse con el código", String.valueOf(linked),
                    new Runnable() { public void run() { LinkPair.forgetAll(act); act.toast(I18n.t("Listo")); act.showSettings(Main.C_CONN); } });
        }
        row(ph, "Descargar iGarage Connect", "La app para el celular (Android 6 o más nuevo)", null,
            new Runnable() { public void run() { act.actualizaciones.linkDialog("iGarage Connect", I18n.t("Instala iGarage Connect en tu celular Android para ver su pantalla aquí."), PhonePanel.DOWNLOAD_URL); } });
        LinearLayout hl = section(body, "Ayuda");
        row(hl, "El celular dice «Ninguna aplic. funciona…»", "Cómo evitar que EasyConnection tome el USB", null,
            new Runnable() { public void run() { act.usbHelp(); } });
    }

    /** Barra de apps: cómo se ve la barra, qué abre cada botón y el cajón. */
    void catDock(LinearLayout body) {
        themeBanner(body);
        final String tid = themeId();
        LinearLayout lay = section(body, "Diseño de la barra");
        if (tid == null)
            segmented(lay, "Barra de botones", "Lateral: los botones van al costado y todo se ve más grande en pantallas bajas como 1280×480. Oculta: el botón Apps va arriba", new String[]{"Normal", "Compacta", "Lateral", "Oculta"},
                act.noDock ? 3 : act.sideDock ? 2 : act.compactDock ? 1 : 0, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putString("dock_mode", i == 3 ? "none" : i == 2 ? "side" : i == 1 ? "compact" : "normal").apply(); act.rebuild();
                }});
        else
            // 2.42: los temas premium no tienen barra compacta ni lateral (cada uno tiene la suya): solo se ve o se oculta.
            // Al volver a mostrarla se conserva la compacta o la lateral que se usaba con el diseño clásico.
            segmented(lay, "Barra de botones", "Con un tema premium, la barra se ve o se oculta. El lado está aquí debajo si el tema lo permite",
                new String[]{"Visible", "Oculta"}, act.noDock ? 1 : 0, new Main.IntCb() { public void on(int i) {
                    if (i == 1) act.prefs.edit().putString("dock_mode", "none").apply();
                    else if (act.noDock) act.prefs.edit().putString("dock_mode", "normal").apply();
                    act.rebuild();
                }});
        if (!act.noDock) {
            if (tid == null && act.sideDock) {
                String rs = act.prefs.getString("rail_side", "auto");
                segmented(lay, "Lado de la barra lateral", "Automático: del lado del reproductor", new String[]{"Automático", "Izquierda", "Derecha"},
                    "left".equals(rs) ? 1 : "right".equals(rs) ? 2 : 0, new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putString("rail_side", i == 1 ? "left" : i == 2 ? "right" : "auto").apply(); act.rebuild();
                    }});
            }
            // 2.42 (#91): el lado de la barra de los temas que lo permiten, aquí donde uno lo busca (antes estaba en
            // Pantalla de inicio → Tema premium). Carbono: a la izquierda o a la derecha (en vertical va abajo).
            if (Carbono.ID.equals(tid) && !act.vertical) {
                segmented(lay, "Lado de la barra", "Del lado del conductor (volante a la derecha: Derecha)", new String[]{"Izquierda", "Derecha"},
                    "right".equals(act.prefs.getString("carb_dock", "left")) ? 1 : 0, new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putString("carb_dock", i == 1 ? "right" : "left").apply(); act.rebuild();
                    }});
            } else if (Prem.cardsId(tid) || Cockpit.ID.equals(tid)) {
                final boolean cd = Prem.cardsId(tid);
                final String key = cd ? "cards_dock" : "ck_dock";
                String cur = act.prefs.getString(key, cd ? "bottom" : "left");
                final String[] keys = {"left", "bottom", "right"};
                int sel = "bottom".equals(cur) ? 1 : "right".equals(cur) ? 2 : 0;
                segmented(lay, "Lado de la barra", cd ? "A los costados, las tarjetas llegan hasta abajo." : "A un costado o abajo de todo.",
                    new String[]{"Izquierda", "Abajo", "Derecha"}, sel, new Main.IntCb() { public void on(int i) {
                        act.prefs.edit().putString(key, keys[i]).apply(); act.rebuild();
                    }});
            }
            toggle(lay, "Nombres de los botones", "Debajo de cada ícono de la barra", act.dockLabels, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean(Ix3.labelKey(), i == 1).apply(); act.rebuild();
            }});
            dimLast(lay, themeOff("dock_labels"));
            final String[] counts = {"4", "5", "6", "7", "8", "9", "10"};
            choice(lay, "Cantidad de botones", "«Apps» siempre queda al final", counts, act.dockCount - 4, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putInt("dock_count", i + 4).apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
            // Aurora, Cobalto, Faro y Carbono: la píldora no deja crecer los íconos más allá de «Grande»
            boolean xlCap = Aurora.ID.equals(tid) || Cobalto.ID.equals(tid) || Faro.ID.equals(tid) || Carbono.ID.equals(tid);
            choice(lay, "Tamaño de los íconos", xlCap ? "Con " + Prem.name(tid) + ", Muy grande y Enorme se ven como Grande" : "«Muy grande» y «Enorme» también agrandan los nombres",
                new String[]{"Pequeño", "Normal", "Grande", "Muy grande", "Enorme"}, Math.max(0, Math.min(4, act.prefs.getInt("dock_icon_size", 1))), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putInt("dock_icon_size", i).apply(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        }
        secIcons(body);
        if (!act.noDock) {
            LinearLayout c = section(body, "Botones (déjalos presionados en el inicio para cambiarlos)");
        for (int i = 0; i < act.dockCount; i++) {
            final int idx = i;
            String t = act.barra.dockTarget(i);
            String what = t.startsWith("app:") ? "App: " + act.labelOf(t.substring(4)) : "Función: " + ("web".equals(t.substring(3)) ? "Navegador web" : act.barra.dockFn(t.substring(3))[1]);
            row(c, "Botón " + (i + 1) + " · " + act.barra.dockName(i), what, null, new Runnable() { public void run() {
                act.carbonoUi.dockMenu(idx, new Runnable() { public void run() { if (act.settingsView != null) act.showSettings(act.settingsCat); } });
            }});
        }
        row(c, "Revisar todos los botones", "Lista rápida de qué abre cada uno, como en el asistente", null, new Runnable() { public void run() {
            act.reviewShortcuts(new Runnable() { public void run() { if (act.settingsView != null) act.showSettings(act.settingsCat); } });
        }});
        }
        LinearLayout fa = section(body, "Apps de cada función");
        String[][] items = {{"radio", "Radio"}, {"bt", "Bluetooth"}, {"cam", "Cámara"}, {"web", "Navegador web"}, {"files", "Archivos"}};
        for (final String[] it : items) {
            row(fa, it[1], null, "web".equals(it[0]) ? appLabel(it[0], "Automático") : act.shortcutLabel(it[0]), new Runnable() { public void run() { act.inicioPred.pickFor(it[0], it[1]); } });
        }
        row(fa, "Música Bluetooth", "La app que hace sonar el Bluetooth (se usa para pasar el sonido)", act.shortcutLabel("btaudio"), new Runnable() { public void run() { act.inicioPred.pickFor("btaudio", "Música Bluetooth"); } });
        LinearLayout dw = section(body, "Cajón de apps");
        int nh = act.cajon.hiddenApps().size();
        row(dw, "Apps ocultas", "No se ven en el cajón, pero siguen instaladas y se pueden poner en los botones", nh == 0 ? I18n.t("Ninguna") : String.valueOf(nh),
            new Runnable() { public void run() { act.cajon.manageHidden(new Runnable() { public void run() { if (act.settingsView != null) act.showSettings(act.settingsCat); } }); } });
        LinearLayout r = section(body, "Restablecer");
        row(r, "Restablecer accesos", "La barra vuelve a lo de siempre y se buscan las apps de fábrica", null, new Runnable() { public void run() {
            SharedPreferences.Editor e = act.prefs.edit();
            for (String k : new String[]{"radio", "bt", "cam", "files", "settings", "aa", "web", "carplay", "music_app", "nav_app"}) e.remove(k);
            for (int i = 0; i < 10; i++) e.remove("dock_" + i).remove("dock_" + i + "_name");
            e.apply();
            act.toast("Accesos restablecidos");
            act.refreshStates();
            act.rebuild();
            act.showSettings(act.settingsCat);
        }});
    }

    void catMapWeather(LinearLayout body) {
        secMapButtons(body);   // 2.42: antes en Pantalla de inicio
        LinearLayout w = section(body, "Clima");
        toggle(w, "Mostrar el clima", "Arriba, junto al saludo (necesita internet)", act.prefs.getBoolean("weather_on", true), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putBoolean("weather_on", i == 1).apply(); act.refreshWeatherNow(); act.showSettings(act.settingsCat);
        }});
        segmented(w, "Unidad", null, new String[]{"°C", "°F"}, "F".equals(act.prefs.getString("temp_unit", "C")) ? 1 : 0, new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putString("temp_unit", i == 1 ? "F" : "C").apply(); act.refreshWeatherNow(); act.showSettings(act.settingsCat);
        }});
        String manual = act.prefs.getString("city_manual", "");
        row(w, "Ciudad", "Vacío = automática por GPS", manual.length() > 0 ? manual : (act.weatherNow != null && act.weatherNow.city != null ? act.weatherNow.city + " (GPS)" : "Automática"),
            edit("city_manual", "Ciudad (vacío = automática por GPS)", ""));
        LinearLayout mo = section(body, "Mapa");
        LinearLayout ml = mo, nv = mo;
        final boolean vid = "both".equals(act.prefs.getString("center_card", "map"));
        segmented(mo, "En la tarjeta del centro", "Mapa y video: desliza la tarjeta para pasar del mapa a los videos de la memoria y las USB", new String[]{"Mapa", "Mapa y video"}, vid ? 1 : 0,
            new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("center_card", i == 1 ? "both" : "map").apply();
                // versión Play en Android 11+: sin carpeta elegida, se abre el selector de carpetas de Android
                if (i == 1 && Canal.PLAY && Store.saf() && !Store.hasTrees()) pickVideoTree(false);
                else if (i == 1 && Main.SDK >= 23 && act.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                    act.requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}, Main.REQ_VIDEO);
                act.rebuild(); act.showSettings(act.settingsCat);
            }});
        dimLast(mo, themeOff("center_card"));
        if (vid) {
            String vd = act.prefs.getString("video_dir", "");
            row(mo, "Carpeta de videos", Canal.PLAY && Store.saf() ? "Toca para elegir la carpeta de tus videos (en la memoria o en una USB)" : "Toca para elegir. Si no eliges una, busca en toda la memoria y en las USB",
                vd.length() == 0 ? I18n.t("Todas") : Canal.PLAY && DocFile.isDoc(vd) ? Store.pretty(vd) : new File(vd).getName(),
                new Runnable() { public void run() { pickVideoDir(); } });
            segmented(mo, "Video en movimiento", "Sobre 5 km/h. La ley prohíbe ver video mientras se conduce",
                new String[]{"Preguntar", "Tapar siempre"}, "cover".equals(act.prefs.getString("video_moving", "ask")) ? 1 : 0, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putString("video_moving", i == 1 ? "cover" : "ask").apply(); act.showSettings(act.settingsCat); }});
            row(mo, "Diagnóstico del video", "Formato de cada video y lo que decodifica la pantalla", null, new Runnable() { public void run() { showVideoDiag(); } });
        }
        segmented(mo, "El mapa apunta", "Según tu dirección: gira con el carro mientras te mueves", new String[]{"Norte arriba", "Según tu dirección"},
            act.prefs.getBoolean("map_heading", false) ? 1 : 0, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("map_heading", i == 1).apply(); LiveMapView.headingUp = i == 1;
                if (act.liveMap != null) act.liveMap.invalidate(); act.showSettings(act.settingsCat);
            }});
        // 2.43 (#62): vista inclinada; (#85): nombre de la calle debajo de la flecha
        segmented(mo, "Vista del mapa", "3D: el mapa se inclina y ves más camino por delante (mejor con «Según tu dirección»). Si la pantalla va lenta, vuelve a 2D",
            new String[]{"2D", "3D"}, act.prefs.getBoolean("map_tilt", false) ? 1 : 0, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("map_tilt", i == 1).apply(); LiveMapView.tilt3d = i == 1;
                if (act.liveMap != null) act.liveMap.invalidate(); act.showSettings(act.settingsCat);
            }});
        toggle(mo, "Nombre de la calle", "Debajo del carro, como en Waze. Con el mapa sin conexión sale del archivo .map; si no, se pregunta por internet",
            act.prefs.getBoolean("map_road_name", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("map_road_name", i == 1).apply(); LiveMapView.roadLabel = i == 1;
                if (i == 0) RoadName.clear();
                if (act.liveMap != null) act.liveMap.invalidate(); act.showSettings(act.settingsCat);
            }});
        // #68: «Abajo» deja ver más camino por delante al navegar con el mapa según la dirección (Centro = como siempre)
        segmented(mo, "Posición del carro", "Abajo: al navegar ves más camino por delante (con el mapa según tu dirección)",
            new String[]{"Centro", "Abajo"}, act.prefs.getInt("map_car_pos", 0) == 1 ? 1 : 0, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putInt("map_car_pos", i).apply(); LiveMapView.carLow = i == 1;
                if (act.liveMap != null) act.liveMap.invalidate(); act.showSettings(act.settingsCat);
            }});
        toggle(ml, "Mapa en vivo", "Apágalo si la pantalla va lenta: queda un mapa de adorno y el velocímetro sigue funcionando", act.prefs.getBoolean("map_live", true), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putBoolean("map_live", i == 1).apply(); act.rebuild(); act.showSettings(act.settingsCat);
        }});
        row(nv, "App de navegación preferida", "Se abre con el botón del mapa (Waze, Maps, OsmAnd… o integrada en el mapa)", act.carbonoUi.autoLabel("nav_app", Main.NAV_PKGS, "Toca para elegir"),
            new Runnable() { public void run() { act.inicioPred.pickFor("nav_app", "Navegación"); } });
        final boolean navIn = "internal".equals(act.prefs.getString("nav_app", null));
        if (navIn) {
            toggle(nv, "Voz de navegación", "Indicaciones paso a paso habladas durante el recorrido", act.prefs.getBoolean("nav_voice", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("nav_voice", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
            toggle(nv, "Tráfico en vivo", "Muestra congestión en el mapa y evita trancones (usa clave gratis de TomTom)", act.prefs.getBoolean("map_traffic", false), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("map_traffic", i == 1).apply();
                LiveMapView.clearTrafficCache();
                if (act.liveMap != null) act.liveMap.invalidate();
                act.showSettings(act.settingsCat);
            }});
            String ttKey = act.prefs.getString("tomtom_key", "").trim();
            row(nv, "Clave gratis de TomTom", "Para capas de tráfico y rutas con tráfico (regístrate gratis en developer.tomtom.com)",
                ttKey.length() > 0 ? "Configurada" : "Ninguna",
                edit("tomtom_key", "Clave API gratis de TomTom", ""));
        }
        LinearLayout m = mo;
        // #86 (RGalindo2004): modo del mapa aparte del de la interfaz (p. ej. menús siempre oscuros y el mapa claro de día)
        final String[] mapModes = {"same", "dark", "light", "auto", "system"};
        final String mapMode = act.prefs.getString("map_theme", "same");
        choice(m, "Modo del mapa", "Aparte del tema de la interfaz. Auto: por horario. Sistema: sigue el modo oscuro de la pantalla",
            new String[]{"Igual que la interfaz", "Oscuro", "Claro", "Auto", "Sistema"},
            Math.max(0, java.util.Arrays.asList(mapModes).indexOf(mapMode)), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putString("map_theme", mapModes[i]).apply();
                act.applyThemeNow(); act.applyAccent(); act.rebuild(); act.showSettings(act.settingsCat);
            }});
        if ("auto".equals(mapMode) && !"auto".equals(act.prefs.getString("theme", "dark"))
                && !act.prefs.getBoolean("auto_bright", false) && !act.prefs.getBoolean("auto_sun", false)) {
            // el horario es el mismo de Apariencia → Tema; aquí se puede cambiar sin pasar la interfaz a Auto
            row(m, "Mapa oscuro desde", null, act.fmtMinutes(act.prefs.getInt("dark_start", 18 * 60)), new Runnable() { public void run() {
                act.askDarkTime("dark_start", 18 * 60, "Mapa oscuro desde");
            }});
            row(m, "Mapa claro desde", null, act.fmtMinutes(act.prefs.getInt("dark_end", 6 * 60)), new Runnable() { public void run() {
                act.askDarkTime("dark_end", 6 * 60, "Mapa claro desde");
            }});
        }
        segmented(m, "Brillo del mapa", "Solo en modo oscuro", new String[]{"Bajo", "Medio", "Alto"}, act.prefs.getInt("map_bright", 1), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putInt("map_bright", i).apply(); act.rebuild();
        }});
        if (navIn) {
            LinearLayout nvp = section(body, "Navegación");
            toggle(nvp, "Evitar peajes", "Intenta evitar vías de peaje al calcular la ruta", act.prefs.getBoolean("nav_avoid_tolls", false), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("nav_avoid_tolls", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
            toggle(nvp, "Evitar autopistas", "Intenta evitar autopistas o vías rápidas", act.prefs.getBoolean("nav_avoid_motorways", false), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("nav_avoid_motorways", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
            toggle(nvp, "Rutas alternativas", "Muestra 2 o 3 opciones de ruta antes de iniciar", act.prefs.getBoolean("nav_alternatives", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("nav_alternatives", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
            toggle(nvp, "Mostrar hora de llegada", "Muestra la hora estimada en lugar del tiempo restante", act.prefs.getBoolean("nav_eta_clock", false), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("nav_eta_clock", i == 1).apply(); act.tarjetas.updateNavHud(); act.showSettings(act.settingsCat);
            }});
        }
        LinearLayout off = section(body, "Mapa sin conexión");
        LiveMapView.loadFile(act);
        String mf = act.prefs.getString("map_file", "");
        row(off, "Archivo del mapa", "Un archivo .map (p. ej. colombia.map) en la memoria de la pantalla o en una USB: el mapa se ve sin internet",
            mf.length() == 0 ? "Ninguno" : LiveMapView.fileMap != null ? LiveMapView.fileMap.name : "Error",
            new Runnable() { public void run() { pickMapFile(); } });
        if (mf.length() > 0) {
            row(off, LiveMapView.fileMap != null ? LiveMapView.fileMap.describe() : I18n.t("No se pudo abrir: " + LiveMapView.fileErr),
                "Toca para dejar de usarlo o borrarlo", null, new Runnable() { public void run() { mapFileOptions(); } });
        }
        row(off, "Descargar un mapa", "Elige tu país: se descarga gratis de OpenStreetMap (mapsforge) y se usa sin internet", null,
            new Runnable() { public void run() {
                if (MapDownload.running || MapDownload.paused(act)) downloadOptions(); else chooseMapToDownload("");
            }});
        dlStatusTv = act.tv("", 13, Main.RED, true);
        dlStatusTv.setPadding((int) (18 * act.s), (int) (4 * act.s), (int) (18 * act.s), (int) (12 * act.s));
        off.addView(dlStatusTv);
        refreshDownloadStatus();
        row(off, "¿Dónde consigo el mapa?", "Mapas gratis de OpenStreetMap por país", null, new Runnable() { public void run() { mapHowTo(); } });
        m = section(body, "Avanzado");
        row(m, "Diagnóstico del mapa", "Fuentes probadas y errores", null, new Runnable() { public void run() {
            new TB(act, Main.dlg()).setTitle("Diagnóstico del mapa")
                .setMessage(act.tarjetas.mapDiag()).setPositiveButton("OK", null).show();
        }});
        row(m, "Fuente del mapa (avanzado)", "URL propia con {z}/{x}/{y}", act.prefs.getString("map_url", "").length() > 0 ? "Personalizada" : "Automática",
            edit("map_url", "URL de teselas {z}/{x}/{y} (vacío = automático)", ""));
        if (navIn) {
            row(m, "Capa de tráfico propia (avanzado)", "URL transparente de tráfico con {z}/{x}/{y}", act.prefs.getString("traffic_url", "").trim().length() > 0 ? "Personalizada" : "Automática",
                edit("traffic_url", "URL capa de tráfico {z}/{x}/{y} (vacío = automático)", ""));
            row(m, "Servidor de rutas OSRM (avanzado)", "URL propia compatible con OSRM (vacío = automático)",
                act.prefs.getString("nav_route_url", "").trim().length() > 0 ? "Personalizada" : "Automática",
                edit("nav_route_url", "URL servidor OSRM (vacío = automático)", ""));
            toggle(m, "Compatibilidad TLS en rutas", "Para radios antiguas donde falle el HTTPS de rutas o búsqueda",
                act.prefs.getBoolean("nav_tls_compat", false), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("nav_tls_compat", i == 1).apply(); act.showSettings(act.settingsCat);
                }});
        }
    }

    TextView dlStatusTv;
    final Runnable dlTicker = new Runnable() { public void run() { refreshDownloadStatus(); } };

    /** Muestra el avance de la descarga debajo de «Descargar un mapa» (se actualiza cada segundo). */
    void refreshDownloadStatus() {
        act.h.removeCallbacks(dlTicker);
        if (dlStatusTv == null || act.settingsView == null || dlStatusTv.getParent() == null) return;
        String st = MapDownload.status(act);
        dlStatusTv.setText(st == null ? "" : st);
        dlStatusTv.setVisibility(st == null ? View.GONE : View.VISIBLE);
        if (MapDownload.running) act.h.postDelayed(dlTicker, 1000);
    }

    /** Lista de continentes / países del servidor de mapas. */
    boolean askedWrite;

    void chooseMapToDownload(final String folder) {
        // Android 6–9: permiso para guardar en Download/iGARAGE (se pide una sola vez). Android 10+ no lo tiene para
        // iGARAGE: el mapa va a la carpeta propia de la app, sin pedir nada.
        if (folder.length() == 0 && Main.SDK >= 23 && Main.SDK <= 28 && !askedWrite
                && act.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askedWrite = true;
            act.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, Main.REQ_STORAGE_W);
            return;
        }
        act.toast("Cargando la lista de mapas…");
        new Thread(new Runnable() { public void run() {
            Net.init(act);
            java.util.List<MapDownload.Entry> list = null;
            String err = null;
            try { list = MapDownload.list(folder); } catch (Throwable e) { err = e instanceof java.net.UnknownHostException ? I18n.t("sin internet") : String.valueOf(e.getMessage()); }
            final java.util.List<MapDownload.Entry> fl = list;
            final String fe = err;
            act.h.post(new Runnable() { public void run() {
                if (act.isFinishing()) return;
                if (fl == null) {
                    new TB(act, Main.dlg()).setTitle("No se pudo cargar la lista de mapas")
                        .setMessage(fe + "\n\n" + I18n.t("Revisa la conexión a internet e inténtalo de nuevo."))
                        .setPositiveButton("OK", null).show();
                    return;
                }
                showMapList(folder, fl);
            }});
        }}).start();
    }

    void showMapList(final String folder, final java.util.List<MapDownload.Entry> list) {
        String[] items = new String[list.size()];
        java.text.DateFormat df = I18n.latin(java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT, I18n.loc));
        for (int i = 0; i < items.length; i++) {
            MapDownload.Entry e = list.get(i);
            if (e.dir) items[i] = e.name + (folder.length() > 0 ? "  ·  " + I18n.t("por regiones") : "") + "  ›";
            else {
                String date = e.date;
                try { date = df.format(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(e.date)); } catch (Throwable ignored) { Guard.soft(ignored); }
                items[i] = e.name + "  ·  " + MapDownload.mb(e.size) + "  ·  " + date;
            }
        }
        android.app.AlertDialog.Builder b = new TB(act, Main.dlg()).setTitle(folder.length() == 0 ? "Elige el continente" : "Elige el mapa")
            .setItems(items, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                MapDownload.Entry e = list.get(w);
                if (e.dir) chooseMapToDownload(e.path); else confirmDownload(e);
            }});
        b.setNegativeButton("Cancelar", null);
        b.show();
    }

    void confirmDownload(final MapDownload.Entry e) {
        File dir = MapDownload.folder(act);
        long free = MapDownload.free(dir.getParentFile() != null && !dir.exists() ? dir.getParentFile() : dir);
        String where = dir.getAbsolutePath().replace(android.os.Environment.getExternalStorageDirectory().getAbsolutePath(), I18n.t("memoria"));
        String msg = I18n.t("Tamaño") + ": " + MapDownload.mb(e.size) + "\n" + I18n.t("Se guarda en") + ": " + where
            + (free >= 0 ? "\n" + I18n.t("Espacio libre") + ": " + MapDownload.mb(free) : "")
            + "\n\n" + I18n.t("Usa datos: mejor con WiFi o un plan amplio. Puedes seguir usando la pantalla; si se corta la señal o la apagas, la descarga continúa después.");
        boolean noRoom = free >= 0 && free < e.size + 20L * 1024 * 1024;
        android.app.AlertDialog.Builder b = new TB(act, Main.dlg()).setTitle(I18n.t("Descargar") + " " + e.name).setMessage(noRoom ? msg + "\n\n⚠ " + I18n.t("No hay espacio suficiente en la memoria.") : msg)
            .setNegativeButton("Cancelar", null);
        if (!noRoom) b.setPositiveButton("Descargar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            act.prefs.edit().putBoolean("map_dl_user_paused", false).apply();
            MapDownload.start(act, e.path, e.name);
            act.toast("Descargando el mapa… puedes seguir usando la pantalla");
            refreshDownloadStatus();
        }});
        b.show();
    }

    /** Descarga en curso o en pausa: pausar, continuar o cancelar. */
    void downloadOptions() {
        final boolean run = MapDownload.running;
        android.app.AlertDialog.Builder b = new TB(act, Main.dlg()).setTitle(run ? "Descarga en curso" : "Descarga en pausa").setMessage(MapDownload.status(act));
        if (run) b.setPositiveButton("Pausar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            act.prefs.edit().putBoolean("map_dl_user_paused", true).apply();
            MapDownload.stop(false);
        }});
        else b.setPositiveButton("Continuar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            act.prefs.edit().putBoolean("map_dl_user_paused", false).apply();
            MapDownload.resume(act);
            refreshDownloadStatus();
        }});
        b.setNeutralButton("Cancelar descarga", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            if (MapDownload.running) MapDownload.stop(true);
            else {
                String dest = act.prefs.getString("map_dl_dest", "");
                if (dest.length() > 0) new File(dest + ".part").delete();
                act.prefs.edit().remove("map_dl_path").remove("map_dl_name").remove("map_dl_dest").remove("map_dl_etag").remove("map_dl_total").apply();
                MapDownload.error = null;
            }
            act.toast("Descarga cancelada");
            if (act.settingsView != null) { act.rebuild(); act.showSettings(act.settingsCat); }
        }});
        b.setNegativeButton("Cerrar", null);
        b.show();
    }

    /** Mapa en uso: dejar de usarlo o, si lo descargó iGARAGE, borrarlo. */
    void mapFileOptions() {
        final String mf = act.prefs.getString("map_file", "");
        final boolean doc = Canal.PLAY && Store.isContent(mf);
        final File f = new File(mf);
        File dir = MapDownload.folder(act);
        boolean ours = !doc && f.getParentFile() != null && f.getParentFile().equals(dir);
        String title = LiveMapView.fileMap != null ? LiveMapView.fileMap.name : doc ? Store.name(Uri.parse(mf)) : f.getName();
        android.app.AlertDialog.Builder b = new TB(act, Main.dlg()).setTitle(title)
            .setMessage(ours ? "Este mapa lo descargó iGARAGE. Puedes dejar de usarlo o borrarlo para liberar espacio." : "Puedes dejar de usar este mapa (el archivo no se borra).")
            .setPositiveButton("Dejar de usarlo", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                act.prefs.edit().remove("map_file").apply();
                LiveMapView.loadFile(act);
                if (doc) Store.release(Uri.parse(mf));
                act.toast("Mapa sin conexión quitado");
                act.rebuild(); act.showSettings(act.settingsCat);
            }})
            .setNegativeButton("Cancelar", null);
        if (ours) b.setNeutralButton("Borrar el archivo", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            act.prefs.edit().remove("map_file").apply();
            LiveMapView.loadFile(act);
            f.delete();
            act.toast("Mapa borrado");
            act.rebuild(); act.showSettings(act.settingsCat);
        }});
        b.show();
    }

    /** Fin de una descarga (correcta o con error). */
    void onMapDownloadFinished() {
        if (MapDownload.error != null) {
            act.toast(I18n.t("Descarga en pausa") + ": " + MapDownload.error);
        } else if (MapDownload.finishedOk && LiveMapView.fileMap != null) {
            MapDownload.finishedOk = false;
            act.toast("Mapa descargado y listo: " + LiveMapView.fileMap.file.getName());
            act.rebuild();
            if (act.settingsView != null) act.showSettings(act.settingsCat);
            return;
        }
        refreshDownloadStatus();
    }

    /** Ayuda: de dónde bajar un mapa .map y dónde ponerlo. */
    void mapHowTo() {
        new TB(act, Main.dlg()).setTitle("Mapa sin conexión")
            .setMessage("1. En un computador o celular, descarga el mapa de tu país (formato mapsforge, gratis):\ndownload.mapsforge.org/maps/v5\n\nColombia:\ndownload.mapsforge.org/maps/v5/south-america/colombia.map\n\n2. Cópialo a una memoria USB o a la carpeta Download de la pantalla.\n\n3. En Ajustes → Mapa y clima → Mapa sin conexión, toca «Archivo del mapa» y elígelo.\n\nEl mapa se usa en el inicio incluso con internet. Para actualizarlo, descarga uno nuevo y reemplaza el archivo.")
            .setPositiveButton("OK", null).show();
    }

    void pickVideo(final VideoCard v) { pickVideo(v, null); }

    /**
     * 2.35: «Elegir video» como un gestor de archivos (botón ☰ o el título del video): almacenamientos, carpetas con
     * «‹»/Atrás y videos con miniatura y duración. Al elegir uno, la lista de reproducción pasa a ser esa carpeta (se
     * recuerda: «video_dir» + «video_flat»). start: null = carpeta del video de ahora, "" = almacenamientos, o una ruta.
     */
    void pickVideo(final VideoCard v, String start) {
        final AlertDialog[] dd = new AlertDialog[1];
        final VideoPicker vp = new VideoPicker(act, v.currentPath(), start, new VideoPicker.Cb() {
            public void chosen(File folder, java.util.List<File> videos, int index) {
                if (!videos.isEmpty() && index >= 0) {
                    act.prefs.edit().putString("video_dir", folder.getAbsolutePath()).putBoolean("video_flat", true).apply();
                    v.playList(videos, index);
                }
                // después de elegir: así, al cerrarse, el video de antes no vuelve a abrirse (Android 4)
                try { if (dd[0] != null) dd[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
            }
            public void addFolder() {
                try { if (dd[0] != null) dd[0].dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
                if (Canal.PLAY) pickVideoTree(true);
            }
        });
        // 2.35 r6: Android 4 (un solo decodificador): el video suelta el decodificador mientras se elige, para las miniaturas
        if (Main.SDK < 21) v.holdForPicker(true);
        dd[0] = new TB(act, Main.dlg()).wide().setTitle("Elegir video").setView(vp).setNegativeButton("Cancelar", null).show();
        dd[0].setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface d) {
            vp.stop(); if (act.videoPicker == vp) act.videoPicker = null;
            v.holdForPicker(false);     // se cerró sin elegir: el video sigue desde donde iba
        }});
        // Atrás sube una carpeta; en los almacenamientos, cierra
        dd[0].setOnKeyListener(new DialogInterface.OnKeyListener() { public boolean onKey(DialogInterface d, int code, android.view.KeyEvent e) {
            if (code != android.view.KeyEvent.KEYCODE_BACK) return false;
            if (e.getAction() == android.view.KeyEvent.ACTION_UP && !vp.up()) d.dismiss();
            return true;
        }});
        act.videoPicker = vp;
    }

    /**
     * 2.35 r5: diagnóstico del video: la pantalla, sus decodificadores de video (qué perfiles y niveles de H.264 declara)
     * y lo último que pasó con cada video (formato, errores, reintentos, primer cuadro). También queda en
     * GarageDiag/video.txt.
     */
    void showVideoDiag() {
        String log = VideoLog.text();
        String msg = VideoLog.device()
                + "\n\n" + I18n.t("Decodificadores de video") + ":\n" + VideoLog.decoders()
                + "\n" + I18n.t("Últimos videos") + ":\n" + (log.length() > 0 ? log : I18n.t("Todavía no se ha abierto ningún video") + "\n")
                + "\n" + I18n.t("Se guarda en GarageDiag/video.txt");
        new TB(act, Main.dlg()).diag().setTitle("Diagnóstico del video").setMessage(msg).setPositiveButton("OK", null).show();
    }

    /**
     * En movimiento, «Sí, seguir viendo»: aviso de cuidado al manejar. Solo si lo confirma se ve el video (hasta que el
     * carro se detenga); la decisión queda en manos del conductor, avisado.
     */
    void confirmVideoMoving(final VideoCard v) {
        new TB(act, Main.dlg()).setTitle("Cuidado al manejar")
            .setMessage("Mantén la vista en el camino. Ver video mientras manejas es peligroso y en muchos países está prohibido. Si sigues, lo haces bajo tu responsabilidad.")
            .setPositiveButton("Seguir viendo", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { v.acceptMoving(); } })
            .setNegativeButton("Cancelar", null).show();
    }

    /** Elegir la carpeta de videos entre las que tienen videos (memoria y USB), o «Todas». */
    void pickVideoDir() {
        // versión Play en Android 11+: sin carpetas elegidas todavía, directo al selector de carpetas de Android
        if (Canal.PLAY && Store.saf() && !Store.hasTrees()) { pickVideoTree(false); return; }
        act.toast("Buscando videos…");
        new Thread(new Runnable() { public void run() {
            final java.util.List<File> found = VideoCard.find("");
            // versión Play en Android 11+: las carpetas elegidas (para «Quitar una carpeta…»; se pregunta al proveedor aquí, fuera de la pantalla)
            final java.util.List<DocFile> trees = Canal.PLAY && Store.saf() ? Store.trees() : new java.util.ArrayList<DocFile>();
            act.h.post(new Runnable() { public void run() {
                if (act.isFinishing()) return;
                final java.util.LinkedHashMap<String, Integer> dirs = new java.util.LinkedHashMap<String, Integer>();
                for (File f : found) { String d = f.getParent(); dirs.put(d, dirs.containsKey(d) ? dirs.get(d) + 1 : 1); }
                final java.util.List<String> keys = new java.util.ArrayList<String>(dirs.keySet());
                final boolean saf = Canal.PLAY && Store.saf();
                final boolean canRemove = saf && !trees.isEmpty();
                String[] items = new String[keys.size() + (saf ? 2 : 1) + (canRemove ? 1 : 0)];
                items[0] = I18n.t("Todas") + "  ·  " + found.size() + " " + I18n.t("videos");
                for (int i = 0; i < keys.size(); i++) items[i + 1] = saf ? Store.pretty(keys.get(i)) + "  ·  " + dirs.get(keys.get(i)) + " " + I18n.t("videos")
                    : new File(keys.get(i)).getName() + "  ·  " + dirs.get(keys.get(i)) + " " + I18n.t("videos") + "\n" + keys.get(i);
                if (saf) items[keys.size() + 1] = I18n.t("Agregar carpeta…");
                if (canRemove) items[keys.size() + 2] = I18n.t("Quitar una carpeta…");
                new TB(act, Main.dlg()).setTitle("Carpeta de videos")
                    .setItems(items, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                        if (saf && w == keys.size() + 1) { pickVideoTree(false); return; }
                        if (canRemove && w == keys.size() + 2) { removeVideoTree(trees); return; }
                        act.prefs.edit().putString("video_dir", w == 0 ? "" : keys.get(w - 1)).putBoolean("video_flat", false).putString("video_last", "").apply();
                        act.rebuild();
                        if (act.settingsView != null) act.showSettings(act.settingsCat);
                    }})
                    .setNegativeButton("Cancelar", null).show();
            }});
        }}, "GarageVideosCarpetas").start();
    }

    /** Busca archivos .map en la memoria y en las USB, y deja elegir uno. */
    void pickMapFile() {
        if (!(Canal.PLAY && Store.saf()) && Main.SDK >= 23 && act.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            act.requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}, Main.REQ_STORAGE);
            return;
        }
        act.toast("Buscando mapas…");
        new Thread(new Runnable() { public void run() {
            final java.util.List<File> found = findMapFiles();
            act.h.post(new Runnable() { public void run() { showMapFiles(found); } });
        }}).start();
    }

    void showMapFiles(final java.util.List<File> found) {
        if (act.isFinishing()) return;
        // versión Play en Android 11+: solo se ven los mapas que descargó iGARAGE; los demás, con el selector de Android
        final boolean saf = Canal.PLAY && Store.saf();
        if (saf && found.isEmpty()) { pickMapDocument(); return; }
        if (found.isEmpty()) {
            new TB(act, Main.dlg()).setTitle("No se encontró ningún mapa")
                .setMessage("No hay archivos .map en la memoria de la pantalla ni en las USB conectadas. Toca «Cómo conseguirlo» para ver de dónde bajarlo.")
                .setPositiveButton("Cómo conseguirlo", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { mapHowTo(); } })
                .setNegativeButton("Cerrar", null).show();
            return;
        }
        String[] items = new String[found.size() + (saf ? 1 : 0)];
        for (int i = 0; i < found.size(); i++) {
            File f = found.get(i);
            items[i] = f.getName() + "  ·  " + (f.length() / (1024 * 1024)) + " MB\n" + f.getParent();
        }
        if (saf) items[items.length - 1] = I18n.t("Buscar el archivo…");
        new TB(act, Main.dlg()).setTitle("Elige el mapa")
            .setItems(items, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w >= found.size()) { pickMapDocument(); return; }
                File f = found.get(w);
                useMapFile(f.getAbsolutePath(), f.getName());
            }})
            .setNegativeButton("Cancelar", null).show();
    }

    /** Pone ese .map (ruta o, en la versión Play, content://…) como mapa sin conexión; false si no sirve. */
    boolean useMapFile(String id, String name) {
        String was = act.prefs.getString("map_file", "");
        act.prefs.edit().putString("map_file", id).apply();
        LiveMapView.loadFile(act);
        if (LiveMapView.fileMap == null) {
            if (was.length() > 0) act.prefs.edit().putString("map_file", was).apply(); else act.prefs.edit().remove("map_file").apply();
            String err = LiveMapView.fileErr;
            LiveMapView.loadFile(act);
            new TB(act, Main.dlg()).setTitle("No se pudo usar este archivo")
                .setMessage(err + "\n\n" + I18n.t("Debe ser un mapa de mapsforge (.map) copiado completo."))
                .setPositiveButton("OK", null).show();
            return false;
        }
        // versión Play: el permiso del mapa de antes (si era uno elegido con el selector) ya no hace falta
        if (Canal.PLAY && Store.isContent(was) && !was.equals(id)) Store.release(Uri.parse(was));
        act.toast("Mapa sin conexión listo: " + name);
        act.rebuild();
        if (act.settingsView != null) act.showSettings(act.settingsCat);
        return true;
    }

    /** Versión Play en Android 11+: el .map se elige con el selector de Android (memoria, USB, …). */
    void pickMapDocument() {
        try { act.startActivityForResult(Store.openDocument("*/*"), Main.REQ_MAP_DOC); }
        catch (Throwable e) { act.toast("No se pudo abrir el selector de archivos"); }
    }

    void mapDocumentPicked(final Uri u) {
        final boolean kept = Store.keep(u);
        final String name = Store.name(u);
        if (!name.toLowerCase(Main.ES).endsWith(".map")) {
            if (kept) Store.release(u);
            new TB(act, Main.dlg()).setTitle("No se pudo usar este archivo")
                .setMessage(I18n.t("Debe ser un mapa de mapsforge (.map) copiado completo.")).setPositiveButton("OK", null).show();
            return;
        }
        if (!useMapFile(u.toString(), name) && kept) Store.release(u);
    }

    /** Versión Play en Android 11+: «Agregar carpeta…» de videos con el selector de carpetas de Android. */
    void pickVideoTree(boolean fromPicker) {
        act.videoTreeFromPicker = fromPicker;
        try { act.startActivityForResult(Store.openTree(), Main.REQ_VIDEO_TREE); }
        catch (Throwable e) { act.toast("No se pudo abrir el selector de archivos"); }
    }

    /**
     * Versión Play en Android 11+: quitar una carpeta elegida con el selector. Se suelta el permiso (Android deja de
     * dársela a iGARAGE); los videos no se borran. Si la carpeta de videos de ahora era esa, vuelve a «Todas».
     */
    void removeVideoTree(final java.util.List<DocFile> trees) {
        String[] names = new String[trees.size()];
        for (int i = 0; i < trees.size(); i++) names[i] = trees.get(i).getName();
        new TB(act, Main.dlg()).setTitle("Quitar una carpeta…")
            .setItems(names, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                final DocFile t = trees.get(w);
                new TB(act, Main.dlg()).setTitle(t.getName())
                    .setMessage("iGARAGE dejará de ver los videos de esta carpeta. Los videos no se borran.")
                    .setPositiveButton("Quitar", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d2, int w2) {
                        String key = DocFile.key(t.tree);
                        Store.release(t.tree);
                        String dir = act.prefs.getString("video_dir", ""), last = act.prefs.getString("video_last", "");
                        SharedPreferences.Editor e = act.prefs.edit();
                        if (key.equals(DocFile.keyOf(dir))) e.putString("video_dir", "").putBoolean("video_flat", false);
                        if (key.equals(DocFile.keyOf(last))) e.putString("video_last", "");
                        e.apply();
                        VideoPicker.forget();
                        act.rebuild();
                        if (act.settingsView != null) act.showSettings(act.settingsCat);
                    }})
                    .setNegativeButton("Cancelar", null).show();
            }})
            .setNegativeButton("Cancelar", null).show();
    }

    void videoTreePicked(Uri u) {
        if (!Store.keep(u)) { act.toast("No se pudo abrir la carpeta"); return; }
        DocFile r = DocFile.root(u);
        if (r == null) { act.toast("No se pudo abrir la carpeta"); return; }
        // la carpeta nueva queda como lista de reproducción (con sus subcarpetas)
        act.prefs.edit().putString("video_dir", r.getPath()).putBoolean("video_flat", false).putString("video_last", "").apply();
        VideoPicker.forget();
        act.rebuild();
        if (act.settingsView != null) act.showSettings(act.settingsCat);
        if (act.videoTreeFromPicker && act.videoCard != null) {
            final VideoCard v = act.videoCard;
            final String start = r.getPath();
            act.h.postDelayed(new Runnable() { public void run() { if (act.videoCard == v) pickVideo(v, start); } }, 600);
        }
        act.videoTreeFromPicker = false;
    }

    /** Archivos .map de más de 1 MB en la memoria interna, tarjetas y USB (hasta 4 carpetas de profundidad). */
    java.util.List<File> findMapFiles() {
        java.util.LinkedHashSet<String> roots = new java.util.LinkedHashSet<String>();
        if (Canal.PLAY && Store.saf()) {
            // versión Play en Android 11+: solo se pueden leer los mapas de iGARAGE (los demás, con el selector)
            roots.add(MapDownload.folder(act).getAbsolutePath());
            roots.add(new File(Store.root(), Backup.DIR).getAbsolutePath());
        } else {
            roots.add(android.os.Environment.getExternalStorageDirectory().getAbsolutePath());
            String sec = System.getenv("SECONDARY_STORAGE");
            if (sec != null) for (String r : sec.split(":")) if (r.length() > 0) roots.add(r);
            roots.add("/storage");
            roots.add("/mnt");
        }
        java.util.ArrayList<File> out = new java.util.ArrayList<File>();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int[] budget = {4000};
        for (String r : roots) scanMaps(new File(r), 0, out, seen, budget);
        java.util.Collections.sort(out, new java.util.Comparator<File>() {
            public int compare(File a, File b) { return a.getName().compareToIgnoreCase(b.getName()); }
        });
        return out;
    }

    void scanMaps(File d, int depth, java.util.List<File> out, java.util.Set<String> seen, int[] budget) {
        if (depth > 4 || budget[0]-- <= 0) return;
        String canon;
        try { canon = d.getCanonicalPath(); } catch (Throwable e) { return; }
        if (!seen.add(canon)) return;
        File[] fs;
        try { fs = d.listFiles(); } catch (Throwable e) { return; }
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (n.equals("Android") || n.equals("obb") || n.equals("asec") || n.equals("secure") || n.equals("runtime")) continue;
                scanMaps(f, depth + 1, out, seen, budget);
            } else if (n.toLowerCase(java.util.Locale.US).endsWith(".map") && f.length() > 1024 * 1024) {
                String c;
                try { c = f.getCanonicalPath(); } catch (Throwable e) { c = f.getAbsolutePath(); }
                if (seen.add(c)) out.add(f);
            }
        }
    }

    /** Ajustes → Asistente de voz (Xiaozhi con internet, comandos fijos sin internet). */
    void catVoz(LinearLayout body) {
        final Voz v = act.voz();
        LinearLayout a = section(body, "Asistente");
        toggle(a, "Mostrar el asistente", "Esfera animada arriba al centro: tócala para abrir el asistente, mantenla presionada para estos ajustes, arrástrala a los lados para moverla",
            v.enabled(), new Main.IntCb() { public void on(int i) { v.setEnabled(i == 1); act.showSettings(act.settingsCat); } });
        row(a, "Volver a centrar la esfera", "Puedes arrastrarla a los lados por la parte de arriba si tapa algo; esto la regresa al centro", null,
            new Runnable() { public void run() { v.centerOrb(); act.toast("Esfera centrada"); } });
        choice(a, "Color del asistente", "La esfera y su panel. «Del tema» toma el color de acento de cada tema",
            Ix3Face.LABELS, Ix3Face.index(v.orbColor()), new Main.IntCb() { public void on(int i) {
                v.setOrbColor(Ix3Face.key(i)); act.showSettings(act.settingsCat);
            }});
        toggle(a, "Usar Xiaozhi con internet", "Si lo apagas, solo funcionan los comandos fijos sin internet",
            v.onlineOn(), new Main.IntCb() { public void on(int i) { v.setOnline(i == 1); act.showSettings(act.settingsCat); } });
        LinearLayout x = section(body, "Cuenta de Xiaozhi");
        row(x, v.activatedNow() ? "Vinculado a xiaozhi.me" : "Vincular con xiaozhi.me",
            v.activatedNow() ? "Toca para volver a vincular (pide un código nuevo de 6 dígitos)" : "Muestra un código de 6 dígitos para escribir en xiaozhi.me → Consola → Agregar dispositivo",
            v.activatedNow() ? "Listo" : "Sin vincular", new Runnable() { public void run() { act.closeSettings(); v.relink(); } });
        row(x, "Servidor propio", "Dirección OTA de un servidor xiaozhi-esp32-server. Vacío = servidor público", v.otaLabel(),
            new Runnable() { public void run() { v.otaDialog(new Runnable() { public void run() { act.showSettings(act.settingsCat); } }); } });
        row(x, "Cómo cambiar el idioma o la voz", "En xiaozhi.me → Consola → Configurar rol: idioma, voz y personalidad del asistente", null,
            new Runnable() { public void run() {
                try { act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://xiaozhi.me/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Throwable e) { act.toast("Abre xiaozhi.me en el navegador"); }
            }});
        LinearLayout o = section(body, "Sin internet");
        row(o, "Probar los comandos sin internet", "«siguiente», «pausa», «sube el volumen», «volumen al 50», «llévame a…», «qué hora es»", null,
            new Runnable() { public void run() { act.closeSettings(); v.testOffline(); } });
    }

    void catMusic(LinearLayout body) {
        LinearLayout ma = section(body, "App de música");
        row(ma, "App de música preferida", "Se abre al tocar el reproductor del inicio", act.carbonoUi.autoLabel("music_app", Main.MUSIC_PKGS, "Toca para elegir"),
            new Runnable() { public void run() { act.inicioPred.pickFor("music_app", "Música"); } });
        LinearLayout c = section(body, "Pista en reproducción");
        // Play pide que la accesibilidad sea solo para personas con discapacidad: en esa versión no va (manifiesto de Play)
        if (!Canal.PLAY) row(c, "Carátula de Android Auto", "Lee la notificación de Open Headunit (accesibilidad)", NotifArt.running ? "Activada" : "Desactivada",
            new Runnable() { public void run() { act.exportarBt.openAccessibility(); } });
        if (Main.SDK >= 18) row(c, "Música de cualquier app", "Spotify, YouTube Music y otras apps de la pantalla (acceso a notificaciones)",
            Modern.notificationAccess(act) ? "Activado" : "Desactivado",
            new Runnable() { public void run() {
                try { act.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Throwable e) { act.carbonoUi.notifAccessAdb(); }
            }});
        final boolean online = act.prefs.getBoolean("cover_online", false);
        toggle(c, "Buscar carátulas en internet", "Si la canción llega sin carátula (p. ej. por Bluetooth), la busca en MusicBrainz y Cover Art Archive y, si no está, en iTunes o Deezer. Solo se envían el título y el artista",
            online, new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("cover_online", i == 1).apply();
                act.coverAsked = act.coverKey = null;
                act.coverArt = null;
                act.exportarBt.renderTrack();
                act.showSettings(act.settingsCat);
            }});
        if (online) row(c, "Probar la búsqueda de carátulas", "Prueba cada servidor con la canción que suena y muestra el error exacto", null,
            new Runnable() { public void run() { act.exportarBt.testCovers(); } });
        if (online) row(c, "Borrar carátulas guardadas", "Las que se bajaron de internet y se guardaron en el equipo", null,
            new Runnable() { public void run() {
                CoverFetch.clear(act);
                act.coverAsked = act.coverKey = null;
                act.coverArt = null;
                act.toast("Carátulas borradas");
            }});
        row(c, "Diagnóstico del reproductor", "Fuente activa, lector de notificaciones y Bluetooth", null, new Runnable() { public void run() { act.showPlayerDiag(); } });
        row(c, "Exportar la app de Bluetooth de fábrica", "Si la música Bluetooth no aparece en el inicio: guarda esa app en un archivo .zip (en la pantalla o en una USB) para enviarlo y que iGARAGE aprenda a leerla. Sin ADB",
            null, new Runnable() { public void run() { act.exportarBt.btExport(); } });
        LinearLayout b = section(body, "Audio Bluetooth");
        row(b, "¿La música Bluetooth se corta o no aparece?", "Qué hacer en cada caso", null, new Runnable() { public void run() { act.bienvenida.btHelp(); } });
        toggle(b, "Volver al Bluetooth al desconectar Android Auto", "Al quitar el cable, abre un instante la app de música Bluetooth para que el sonido siga por Bluetooth",
            act.prefs.getBoolean("aa_off_bt", true), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("aa_off_bt", i == 1).apply(); act.showSettings(act.settingsCat);
            }});
        if (act.clwBt) {
            row(b, "Escuchar el Bluetooth", "En esta pantalla, toca ▶ en el inicio: iGARAGE pasa el sonido a Bluetooth (por ejemplo, si venías de la radio)", null, null);
            toggle(b, "Pasar a Bluetooth al dar play en el celular (en prueba)", "Abre un instante «Audio Bluetooth» y vuelve. En algunas pantallas no detecta el play del celular",
                act.prefs.getBoolean("bt_auto3", false), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("bt_auto3", i == 1).apply(); act.showSettings(act.settingsCat);
                }});
            row(b, "Probar ahora", "Abre «Audio Bluetooth» un instante y vuelve al inicio", null,
                new Runnable() { public void run() { act.closeSettings(); act.openBtAudioApp(true); } });
        } else {
            toggle(b, "Abrir la app de música Bluetooth al conectar el celular", "Para pantallas que solo dejan sonar el Bluetooth con su app abierta: la abre un momento y vuelve al inicio",
                act.prefs.getBoolean("bt_open_connect", false), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("bt_open_connect", i == 1).apply(); act.showSettings(act.settingsCat);
                }});
            ComponentName cn = act.btMusicApp();
            row(b, "App de música Bluetooth", "La que hace sonar el Bluetooth en esta pantalla",
                cn != null ? act.labelOf(cn.flattenToString()) : "No encontrada",
                new Runnable() { public void run() { act.inicioPred.pickFor("btaudio", "Música Bluetooth"); } });
            segmented(b, "Tiempo antes de volver al inicio", "Súbelo si el audio se corta al volver", new String[]{"1,5 s", "2,5 s", "4 s"},
                act.prefs.getInt("bt_return_ms", 2500) <= 1500 ? 0 : act.prefs.getInt("bt_return_ms", 2500) >= 4000 ? 2 : 1, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("bt_return_ms", i == 0 ? 1500 : i == 2 ? 4000 : 2500).apply(); act.showSettings(act.settingsCat);
                }});
            row(b, "Probar ahora", "Abre la app de música Bluetooth y vuelve al inicio", null,
                new Runnable() { public void run() { act.closeSettings(); act.openBtAudioApp(true); } });
        }
        LinearLayout a = section(body, "Avanzado");
        row(a, "Avisos extra de música", "Nombres de avisos (broadcast) de otros equipos", act.prefs.getString("extra_actions", "").length() > 0 ? "Configurados" : "Ninguno",
            edit("extra_actions", "Acciones de aviso extra (separadas por coma)", ""));
    }

    void catSystem(LinearLayout body) {
        LinearLayout lg = section(body, "Idioma");
        String lpref = I18n.pref(act.prefs);
        int li = java.util.Arrays.asList(I18n.CODES).indexOf(lpref);
        row(lg, "Idioma", "Automático: el del sistema", li >= 0 ? I18n.NAMES[li] : I18n.t("Automático"), new Runnable() { public void run() {
            final String[] opts = new String[I18n.NAMES.length + 1];
            opts[0] = I18n.t("Automático");
            System.arraycopy(I18n.NAMES, 0, opts, 1, I18n.NAMES.length);
            int sel = java.util.Arrays.asList(I18n.CODES).indexOf(I18n.pref(act.prefs)) + 1;
            new TB(act, Main.dlg()).raw()
                .setTitle(I18n.t("Idioma"))
                .setSingleChoiceItems(opts, sel, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                    d.dismiss();
                    act.setLanguage(w == 0 ? "auto" : I18n.CODES[w - 1]);
                    act.showSettings(act.settingsCat);
                }})
                .show();
        }});
        LinearLayout bk = section(body, "Copia de seguridad");
        long lastBk = act.prefs.getLong("backup_last", 0);
        row(bk, "Guardar una copia", "Ajustes, mantenimientos, kilometraje y la foto del vehículo en un archivo, en la pantalla o en una USB. Nada se sube a internet",
            lastBk > 0 ? I18n.sdf("d MMM, HH:mm").format(new Date(lastBk)) : null, new Runnable() { public void run() { act.copias.backupSave(); } });
        row(bk, "Restaurar una copia", "Recupera todo después de restablecer la pantalla, o pásalo a otra pantalla", null, new Runnable() { public void run() { act.copias.backupRestore(); } });
        toggle(bk, "Copia automática", Canal.PLAY && Store.saf() ? "Cada vez que cambias algo se actualiza una copia en la carpeta Download/iGARAGE" : "Cada vez que cambias algo se actualiza una copia en la pantalla y en la USB que esté conectada", act.prefs.getBoolean("backup_auto", false), new Main.IntCb() { public void on(int i) {
            act.prefs.edit().putBoolean("backup_auto", i == 1).apply();
            if (i == 1) { act.h.removeCallbacks(act.autoBackup); act.h.postDelayed(act.autoBackup, 500); }
            act.showSettings(act.settingsCat);
        }});
        LinearLayout hm = section(body, "Al encender");
        final boolean def = act.inicioPred.isDefaultHome();
        row(hm, "Launcher predeterminado", "La que aparece al encender y al tocar Inicio", def ? "iGARAGE ✓" : "Otra · toca para cambiar", new Runnable() { public void run() {
            if (act.inicioPred.isDefaultHome()) act.inicioPred.homeHelp(); else act.inicioPred.makeDefaultHome();
        }});
        // 2.47 (Keishan_k, A18 con Android 13): desde Android 10, abrirse solo necesita «Mostrar sobre otras apps»
        final boolean needOverlay = !Canal.PLAY && Main.SDK >= 29 && !Modern.canOverlay(act);
        toggle(hm, "Abrir iGARAGE al encender", !Canal.PLAY && Main.SDK >= 29
                ? (act.prefs.getBoolean("boot_open", false) && needOverlay ? "Falta el permiso «Mostrar sobre otras apps»: toca para darlo"
                    : "Para pantallas que siempre arrancan en su menú de fábrica. En Android 10 o más pide «Mostrar sobre otras apps»")
                : Main.SDK >= 29 ? "Para pantallas que siempre arrancan en su menú de fábrica (Android 4 a 9)"
                : "Para pantallas que siempre arrancan en su menú de fábrica",
            act.prefs.getBoolean("boot_open", false), new Main.IntCb() { public void on(int i) {
                act.prefs.edit().putBoolean("boot_open", i == 1).apply();
                if (i == 1 && needOverlay) act.exportarBt.askOverlay(); else act.showSettings(act.settingsCat);
            }});
        if (!Canal.PLAY) {
            final boolean gOn = act.prefs.getBoolean("home_guard", false);
            toggle(hm, "Volver a iGARAGE al tocar Inicio", gOn && !NotifArt.running
                    ? "Falta activar la Accesibilidad de iGARAGE: toca para abrirla"
                    : "Para pantallas que vuelven a su menú de fábrica aunque iGARAGE sea el launcher. Usa la Accesibilidad de iGARAGE",
                gOn, new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("home_guard", i == 1).apply();
                    NotifArt.refresh();
                    if (i == 1 && !NotifArt.running) act.exportarBt.askGuardAccess(); else act.showSettings(act.settingsCat);
                }});
        }
        // 2.21 (rvilonen-spec, #15): abrir una app al encender (la radio, para que empiece a sonar) y volver al inicio
        String bootApp = act.prefs.getString("boot_app", "");
        row(hm, "Abrir una app al encender", "iGARAGE la abre un momento al arrancar (por ejemplo la radio, para que empiece a sonar) y vuelve al inicio",
            bootApp.length() > 0 ? act.labelOf(bootApp) : I18n.t("Ninguna"), new Runnable() { public void run() {
                List<String[]> extra = new ArrayList<String[]>();
                extra.add(new String[]{"none", "Ninguna", null});
                act.carbonoUi.pickApp("Abrir una app al encender", extra, null, true, new Main.TargetCb() { public void on(String t) {
                    if (t.startsWith("app:")) act.prefs.edit().putString("boot_app", t.substring(4)).apply();
                    else act.prefs.edit().remove("boot_app").apply();
                    act.showSettings(act.settingsCat);
                }});
            }});
        // #60 (VishwaPrabhathiya): que la app elegida además empiece a sonar (apagado de fábrica)
        if (bootApp.length() > 0)
            toggle(hm, "Reproducir al abrir", "Le pide a la app que empiece a sonar. Casi todas las apps de música lo aceptan; algunas radios de fábrica no",
                act.prefs.getBoolean("boot_play", false), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("boot_play", i == 1).apply(); act.showSettings(act.settingsCat);
                }});
        // 2.38 (#80, #48): bienvenida con el logo y saludo por voz; al activarla la voz viene encendida y se muestra una vez
        final boolean wOn = act.prefs.getBoolean("welcome_on", false);
        toggle(hm, "Bienvenida al encender", "Una luz pasa detrás del logo y del nombre, todo se ilumina y te saluda (unos 7 segundos). Tócala para saltarla",
            wOn, new Main.IntCb() { public void on(int i) {
                SharedPreferences.Editor e = act.prefs.edit().putBoolean("welcome_on", i == 1);
                if (i == 1) e.putBoolean("welcome_voice", true);
                e.apply();
                act.showSettings(act.settingsCat);
                if (i == 1) act.bienvenida.showWelcome(-1);
            }});
        // Logo del inicio: iGARAGE en rojo (de fábrica) o el logo de la marca del vehículo
        final boolean brandLogo = "custom".equals(act.prefs.getString("boot_logo", ""));
        choice(hm, "Logo del inicio", "Lo que se ilumina al encender. Con el logo de la marca, elige una imagen (PNG sin fondo o con fondo liso)",
            new String[]{"iGARAGE", "Logo de la marca"}, brandLogo ? 1 : 0, new Main.IntCb() { public void on(int i) {
                if (i == 1) act.pickBootLogo();
                else { act.prefs.edit().remove("boot_logo").apply(); act.deleteFile(Main.BOOT_LOGO); act.showSettings(act.settingsCat); }
            }});
        if (brandLogo)
            row(hm, "Texto bajo el logo", "Vacío = «GARAGE»", act.prefs.getString("boot_word", ""), edit("boot_word", "Texto bajo el logo", ""));
        if (wOn) {
            String note = Welcome.voiceNote;
            toggle(hm, "Saludo por voz", note != null ? note : "Con la voz de la pantalla, sin internet. Si no hay voz para tu idioma, solo sale el texto",
                act.prefs.getBoolean("welcome_voice", true), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putBoolean("welcome_voice", i == 1).apply(); act.showSettings(act.settingsCat);
                }});
            row(hm, "Ver la bienvenida", act.prefs.getString("user_name", "").trim().length() == 0
                    ? "Para que te salude por tu nombre, escríbelo en Tu vehículo → Tu nombre" : null, null,
                new Runnable() { public void run() { act.bienvenida.showWelcome(-1); } });
        }
        // Salidas (issue #9): una pantalla Android 11 quedó atrapada en iGARAGE tras elegirlo como launcher desde su
        // modo fábrica (toda app, incluso la ventana de desinstalar, se abría y volvía a iGARAGE).
        // 2.42: antes al final de Pantalla de inicio
        secIdle(body);
        secFullscreen(body);
        LinearLayout out = section(body, "Salir de iGARAGE");
        row(out, "Abrir el launcher de fábrica", "Sale de iGARAGE sin desinstalarlo", null, new Runnable() { public void run() { act.inicioPred.openFactoryLauncher(); } });
        row(out, "Desactivar iGARAGE", "Si la pantalla quedó atrapada en iGARAGE: se apaga solo, sin ventanas de Android", null, new Runnable() { public void run() { act.inicioPred.confirmDisableSelf(); } });
        row(out, "Desinstalar iGARAGE", "Android pide confirmar", null, new Runnable() { public void run() { act.inicioPred.uninstallSelf(); } });
        if (act.getPackageName().endsWith(".debug")) {
            LinearLayout sm = section(body, "Versión de prueba");
            choice(sm, "Simular pantalla", "Para probar otros tamaños en una tablet o celular", new String[]{"Real", "1024×600", "1280×720", "1920×720", "2000×1200", "1280×480", "768×1024", "1080×1920"},
                act.prefs.getInt("sim_screen", 0), new Main.IntCb() { public void on(int i) {
                    act.prefs.edit().putInt("sim_screen", i).apply(); act.rebuild(); act.showSettings(act.settingsCat);
                }});
        }
        LinearLayout c = section(body, "Equipo");
        row(c, "Ajustes del equipo", "Los ajustes de la pantalla (los de la marca si los tiene)", null, new Runnable() { public void run() {
            act.openSystemSettings();
        }});
        row(c, "Asistente de configuración inicial", "Nombre, vehículo, color y foto", null, new Runnable() { public void run() { act.closeSettings(); act.wizard(); } });
        LinearLayout k = section(body, "Compatibilidad");
        row(k, "Qué funciona en esta pantalla", "Cada función, desde qué Android sirve y su estado aquí", null, new Runnable() { public void run() { act.bienvenida.showCompat(); } });
        LinearLayout d = section(body, "Soporte");
        row(d, "Exportar diagnóstico", Canal.PLAY ? "Guarda información de las apps de audio en la carpeta Download" : "Guarda información de las apps de audio en la memoria interna", null, new Runnable() { public void run() { act.runDiag(); } });
    }
}
