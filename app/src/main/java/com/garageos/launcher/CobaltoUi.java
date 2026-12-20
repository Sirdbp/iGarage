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
final class CobaltoUi {
    final Main act;

    CobaltoUi(Main act) { this.act = act; }


    void cobaltoMetrics() {
        float W0 = act.auroraUi.premW(), bottom = act.dockTop - (act.noDock ? 16 : 12);
        act.premHeadH = 0;
        act.premWide = false;
        act.cobTempH = act.prefs.getBoolean("weather_on", true) ? 52 : 0;
        act.mapX = 16;
        if (act.mapOnly) {
            act.mapY = act.premHeadY;
            act.mapW = W0 - 32;
        } else if (act.vertical) {
            act.cobCardsH = act.shortVertical ? 360 : 450;   // más altas: llegan hasta el mapa
            act.cobCardsY = bottom - act.cobCardsH;
            act.mapY = act.premHeadY + (act.cobTempH > 0 ? act.cobTempH + 8 : 0);
            act.mapW = W0 - 32;
            bottom = act.cobCardsY;   // el difuminado termina donde empiezan las tarjetas
        } else {
            act.cobColW = 256 + Math.min(60, Math.max(0, act.ex) / 6f);
            float px = W0 - 16 - 2 * act.cobColW;   // reproductor y vehículo pegados (como la referencia)
            act.mapY = act.premHeadY + (act.cobTempH > 0 ? act.cobTempH + 8 : 0);
            // el difuminado termina donde empieza el reproductor (un poco por debajo de su borde inclinado)
            act.mapW = px - 16 + cobSkew(act.cobColW, bottom - act.premHeadY) * 0.5f;
        }
        act.mapH = Math.max(120, bottom - act.mapY);
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
    }

    void buildCobalto() {
        act.premHeadViews.clear();
        float W0 = act.auroraUi.premW();
        if (act.cobTempH > 0) buildCobTemp(24, act.premHeadY, (act.vertical ? W0 - 32 : act.mapW) - 8, act.cobTempH);
        if (act.vertical) {
            float cw = (W0 - 32) / 2;
            buildCobMusic(16, act.cobCardsY, cw, act.cobCardsH);
            buildCobCar(16 + cw, act.cobCardsY, cw, act.cobCardsH);
        } else {
            float top = act.premHeadY, hh = act.dockTop - (act.noDock ? 16 : 12) - top;
            float vx = W0 - 16 - act.cobColW, px = vx - act.cobColW;
            buildCobMusic(px, top, act.cobColW, hh);
            buildCobCar(vx, top, act.cobColW, hh);
        }
    }

    /** Temperatura sobre el mapa: ícono, grados en grande, estado y máxima/mínima. */
    void buildCobTemp(float x, float y, float w, float hh) {
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        act.panelWxIc = act.icon("cloud", 34);
        row.addView(act.panelWxIc, new LinearLayout.LayoutParams((int) (34 * act.s), (int) (34 * act.s)));
        act.panelWxTemp = act.tv("--°", 30, Main.TEXT, true);
        act.panelWxTemp.setPadding((int) (10 * act.s), 0, (int) (12 * act.s), 0);
        row.addView(act.panelWxTemp);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        act.panelWxDesc = act.tv("Clima", 14, Main.TEXT, false);
        col.addView(act.panelWxDesc);
        act.panelWxHiLo = act.tv("", 12, Main.MUTED, false);
        col.addView(act.panelWxHiLo);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        act.panelWxHours = null;
        act.panelWx = row;
        act.place(act.board, row, x, y, w, hh);
        act.premHeadViews.add(row);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.tarjetas.showWeatherDetail(); } });
        act.tarjetas.showPanelWeather();
    }

    /** Reproductor: carátula redonda con el avance alrededor, canción y artista centrados y los controles abajo. */
    /** Inclinación de las tarjetas de Cobalto (el borde de arriba corrido a la derecha), en unidades del lienzo. */
    float cobSkew(float w, float hh) { return Math.min(w * 0.22f, hh * 0.15f); }

    /** Centro horizontal de una tarjeta inclinada a la altura y (el borde izquierdo se corre hacia la derecha al bajar). */
    static float cobMid(float w, float hh, float sk, float y) { return (w + sk * Math.max(0, Math.min(1, y / hh))) / 2; }

    void buildCobMusic(float x, float y, float w, float hh) {
        final FrameLayout card = new FrameLayout(act);
        final float sk = act.vertical ? 0 : cobSkew(w, hh);   // en vertical, rectas (mismas luces y línea)
        card.setBackground(new Cobalto.SkewCard(Main.LIGHT, 24 * act.s, sk * act.s, act.s));
        act.place(act.board, card, x, y, w, hh);
        act.premHeadViews.add(card);
        float m = 16;
        act.placeWrap(card, act.tv("Música", 12, Main.MUTED, true), m + 6, 16);
        act.sourceTv = act.tv("", 11, Main.RED, true);
        act.sourceTv.setGravity(Gravity.RIGHT);
        act.place(card, act.sourceTv, w * 0.38f, 14, w * 0.62f - m, 16);
        // elementos grandes: carátula, títulos y botones
        float d = act.vertical ? Math.min(w * 0.56f, hh * 0.40f) : Math.min(w * 0.72f, hh * 0.44f);
        float ps = act.vertical ? 56 : 60, bs = ps - 8;
        float tH = act.vertical ? 24 : 28, aH = act.vertical ? 20 : 22;
        float block = d + 14 + tH + 2 + aH + 4 + 16, avail = hh - 38 - 16, total = block + 16 + ps;
        float y0 = 38 + Math.max(0, (avail - total) / 2);
        act.playerArt = new PlayerArt(act, act.s, act.asset("ic/music_note.png"));
        // todo centrado en la parte visible de la tarjeta a esa altura (el borde izquierdo está inclinado)
        act.place(card, act.playerArt, cobMid(w, hh, sk, y0 + d / 2) - d / 2, y0, d, d);
        float ty = y0 + d + 14;
        float tx = sk * (ty + 30) / hh + m, tw = w - m - tx;
        act.trackTv = act.tv("Nada sonando", act.vertical ? 18 : 20, Main.TEXT, true);
        act.trackTv.setGravity(Gravity.CENTER_HORIZONTAL);
        act.place(card, act.trackTv, tx, ty, tw, tH);
        act.artistTv = act.tv("Radio, Bluetooth o USB", act.vertical ? 14 : 15, Main.MUTED, false);
        act.artistTv.setGravity(Gravity.CENTER_HORIZONTAL);
        act.place(card, act.artistTv, tx, ty + tH + 2, tw, aH);
        act.timePosTv = act.tv("", 11, Main.MUTED, false);
        act.timePosTv.setGravity(Gravity.CENTER_HORIZONTAL);
        act.place(card, act.timePosTv, tx, ty + tH + 2 + aH + 4, tw, 16);
        float ry = y0 + block + 16, cx = cobMid(w, hh, sk, ry + ps / 2);
        float aw = w - sk * (ry + ps) / hh - 16;   // ancho visible a la altura de los botones
        if (ps + 2 * bs + 16 > aw) { bs = Math.max(36, (aw - ps - 16) / 2); }
        float sp = Math.max(4, Math.min(20, (aw - ps - 2 * bs) / 4));
        final View prev = act.circleIcon("skip_previous", bs, bs * 0.56f, 0), next = act.circleIcon("skip_next", bs, bs * 0.56f, 0);
        prev.setBackground(act.round(Prem.soft(Main.LIGHT), bs / 2));
        next.setBackground(act.round(Prem.soft(Main.LIGHT), bs / 2));
        View play = act.circleIcon("play_arrow", ps, ps * 0.5f, Main.RED);
        act.place(card, prev, cx - ps / 2 - sp - bs, ry + (ps - bs) / 2, bs, bs);
        act.place(card, play, cx - ps / 2, ry, ps, ps);
        act.place(card, next, cx + ps / 2 + sp, ry + (ps - bs) / 2, bs, bs);
        act.playIc = (ImageView) ((FrameLayout) play).getChildAt(0);
        final View.OnClickListener goPrev = act.mediaClick(KeyEvent.KEYCODE_MEDIA_PREVIOUS), goNext = act.mediaClick(KeyEvent.KEYCODE_MEDIA_NEXT);
        prev.setOnClickListener(goPrev);
        play.setOnClickListener(act.mediaClick(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        next.setOnClickListener(goNext);
        card.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getX(); y0 = e.getY(); return false; }
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return false;
                float dx = e.getX() - x0, dy = e.getY() - y0;
                if (Math.abs(dx) < 50 * act.s || Math.abs(dx) < 2 * Math.abs(dy)) return false;
                MotionEvent c = MotionEvent.obtain(e);
                c.setAction(MotionEvent.ACTION_CANCEL);
                v.onTouchEvent(c);
                c.recycle();
                (dx < 0 ? goNext : goPrev).onClick(v);
                return true;
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { act.showPlayerDiag(); return true; } });
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.carbonoUi.openMusicApp(); } });
        act.exportarBt.renderTrack();
    }

    /** Vehículo: velocímetro arriba (digital, analógico o mixto), el auto en el medio y el mantenimiento abajo. */
    void buildCobCar(float x, float y, float w, float hh) {
        FrameLayout card = new FrameLayout(act);
        final float sk = act.vertical ? 0 : cobSkew(w, hh);
        card.setBackground(new Cobalto.SkewCard(Main.LIGHT, 24 * act.s, sk * act.s, act.s));
        act.place(act.board, card, x, y, w, hh);
        act.premHeadViews.add(card);
        float m = 14;
        // nombre del vehículo y su etiqueta en el color de acento (la de Tu vehículo, como en el inicio de siempre)
        LinearLayout nameRow = new LinearLayout(act);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        act.carTv = act.tv(act.prefs.getString("car_name", "Mi vehículo"), 12, Main.MUTED, true);
        act.carTv.setMaxWidth((int) ((w - 2 * m - 80) * 0.6f * act.s));
        nameRow.addView(act.carTv);
        String tag = act.prefs.getString("car_tag", "").trim();
        TextView chip = act.tv(tag, 10, Color.WHITE, true);
        chip.setPadding((int) (7 * act.s), (int) (2 * act.s), (int) (7 * act.s), (int) (2 * act.s));
        chip.setBackground(act.round(Main.RED, 7));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.leftMargin = (int) (8 * act.s);
        nameRow.addView(chip, clp);
        if (tag.length() == 0) chip.setVisibility(View.GONE);
        act.chipTv = chip;
        act.place(card, nameRow, m + 8, 13, w - 2 * m - 80, 22);
        LinearLayout g = new LinearLayout(act);
        g.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        act.gpsDot = new View(act);
        act.gpsDot.setBackground(act.round(Main.MUTED, 4));
        g.addView(act.gpsDot, new LinearLayout.LayoutParams((int) (7 * act.s), (int) (7 * act.s)));
        act.gpsTv = act.tv("GPS", 10, Main.MUTED, false);
        act.gpsTv.setPadding((int) (5 * act.s), 0, 0, 0);
        g.addView(act.gpsTv);
        act.place(card, g, w - m - 100, 16, 100, 16);
        float stripH = 38, stripY = hh - stripH - 14;
        float top = 36, gh = act.carSpeed ? Math.min(hh * 0.42f, w * 0.78f) : 0;
        // velocímetro
        final int speedo = act.carSpeed ? act.prefs.getInt("speedo", 0) : 0;
        LinearLayout sv = new LinearLayout(act);
        sv.setBaselineAligned(true);
        sv.setGravity(Gravity.CENTER);
        act.speedTv = act.tv("0", act.vertical ? 52 : 60, Main.TEXT, true);
        TextView unit = act.tv(act.tarjetas.useMph() ? "mph" : "km/h", 14, Main.MUTED, false);
        unit.setPadding((int) (6 * act.s), 0, 0, 0);
        sv.addView(act.speedTv);
        sv.addView(unit);
        act.carGauge = null;
        if (act.carSpeed && speedo > 0) {
            act.carGauge = new Gauge(act, act.s);
            act.carGauge.setColors(Main.RED, Main.TEXT, Main.SOFT);
            act.carGauge.setUnit(act.tarjetas.useMph());
            act.carGauge.setNumber(speedo == 2);
            act.carGauge.setCompact(gh < 170);
            float gx = sk * (top + gh / 2) / hh;   // centrado en la parte visible (borde inclinado)
            act.place(card, act.carGauge, 10 + gx, top, w - 20 - gx, gh);
        } else if (act.carSpeed) {
            float gx = sk * (top + gh / 2) / hh;
            act.place(card, sv, 10 + gx, top, w - 20 - gx, gh);
        }
        // la foto de Tu vehículo (como el inicio de siempre). Recortada (fondo transparente): completa y centrada, con
        // sombra suave. Con fondo: recuadro redondeado. Sin foto: tocar para ponerla.
        float cy = top + gh + (act.carSpeed ? 4 : 0), ch = (act.oilHome ? stripY - 8 : hh - 12) - cy;
        float px0 = sk * (cy + ch) / hh + m, pw = w - m - px0;
        final boolean oilTap = act.oilHome;
        View.OnClickListener cardTap = new View.OnClickListener() { public void onClick(View v) {
            if (oilTap) act.mant.badgeMenu(); else act.showSettings(Main.C_VEHICLE);
        }};
        View.OnLongClickListener photoLong = new View.OnLongClickListener() {
            public boolean onLongClick(View v) { act.photoMenu(); return true; }
        };
        Bitmap photo = CarPhoto.load(act);
        if (photo != null) {
            boolean cut = false;
            try { cut = CarPhoto.hasTransparency(photo); } catch (Throwable ignored) { Guard.soft(ignored); }
            View pv;
            // en el mismo recuadro que «Toca para poner la foto»: completa, centrada y sin cortarse
            if (cut) {
                pv = new Cobalto.CarFit(act, photo);
                act.place(card, pv, px0, cy + 4, pw, ch - 8);
            } else {
                ImageView car = new ImageView(act);
                car.setImageBitmap(CarPhoto.cardCrop(photo, (int) (pw * act.s), (int) ((ch - 8) * act.s), 16 * act.s));
                car.setScaleType(ImageView.ScaleType.FIT_CENTER);
                act.place(card, car, px0, cy + 4, pw, ch - 8);
                pv = car;
            }
            pv.setOnClickListener(cardTap);
            pv.setOnLongClickListener(photoLong);
        } else if (Main.emptyPhotoSlot) {
            final View slot = new View(act);
            act.place(card, slot, px0, cy + 4, pw, ch - 8);
            slot.postDelayed(new Runnable() { public void run() {
                int[] l = new int[2];
                slot.getLocationOnScreen(l);
                android.util.Log.w("GaragePromo", "hueco " + l[0] + "," + l[1] + "," + slot.getWidth() + "," + slot.getHeight());
            }}, 2500);
        } else {
            LinearLayout ph = new LinearLayout(act);
            ph.setOrientation(LinearLayout.VERTICAL);
            ph.setGravity(Gravity.CENTER);
            ph.setBackground(act.round(Prem.soft(Main.LIGHT), 16));
            float is = Math.min(56, ch * 0.45f);
            ImageView ic = act.icon("directions_car", is);
            ic.setAlpha(0.4f);
            ph.addView(ic, new LinearLayout.LayoutParams((int) (is * act.s), (int) (is * act.s)));
            TextView t = act.tv("Toca para poner la foto de tu vehículo", 12, Main.MUTED, false);
            t.setSingleLine(false);
            t.setMaxLines(2);
            t.setGravity(Gravity.CENTER);
            t.setPadding((int) (10 * act.s), (int) (4 * act.s), (int) (10 * act.s), 0);
            ph.addView(t, new LinearLayout.LayoutParams(-1, -2));
            if (ch < 90) t.setVisibility(View.GONE);
            act.place(card, ph, px0, cy + 4, pw, ch - 8);
            ph.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { act.pickPhoto(); } });
        }
        float ox = sk * (stripY + stripH) / hh + m;   // la barrita del mantenimiento sigue el borde inclinado
        if (act.oilHome) act.carbonoUi.premOilStrip(card, ox, stripY, w - ox - m, stripH);
        else { act.oilValTv = null; act.oilBar = null; act.oilBarBg = null; act.oilLblTv = null; act.oilIc = null; }
        card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (act.oilHome) act.mant.badgeMenu(); else act.showSettings(Main.C_VEHICLE);
        }});
    }
}
