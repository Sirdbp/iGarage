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
final class AuroraUi {
    final Main act;

    AuroraUi(Main act) { this.act = act; }


    /**
     * «Solo mapa» con transición: se toma una foto del inicio actual, se arma el nuevo debajo y la foto se desvanece
     * subiendo, mientras la cabecera baja y aparece (al volver) o el mapa sube a su sitio (al agrandarlo). Todo con
     * animaciones de vista (API 16) y sin volver a medir el mapa en cada cuadro: fluido también en el Picanto.
     */
    /** Mueve la tarjeta del mapa hasta su sitio redibujando el mapa en cada cuadro (el fondo de las esquinas y la
     *  transparencia se recalculan con la posición: así no se ve corrido mientras se mueve). */
    void slideMap(final View v, float from, android.animation.TimeInterpolator in, long delay, long dur, final Runnable end) {
        v.setTranslationY(from);
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(from, 0f);
        va.setDuration(dur);
        va.setStartDelay(delay);
        va.setInterpolator(in);
        if (end != null) va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { end.run(); }
        });
        final boolean slow = slowScreen();
        if (slow) {
            // pantallas modestas (Android 4.x, como el Picanto): el mapa se dibuja una vez en una capa y solo se mueve
            // esa capa; al terminar se redibuja en su sitio (esquinas y transparencia alineadas otra vez)
            v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                    if (act.liveMap != null) act.liveMap.invalidate();
                }
            });
        }
        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) {
                v.setTranslationY((Float) a.getAnimatedValue());
                if (!slow && act.liveMap != null) act.liveMap.invalidate();
            }
        });
        va.start();
    }

    /** Android 4.x: pantallas de carro de gama baja. Animaciones un poco más largas y con capas. */
    static boolean slowScreen() { return Main.SDK < 21; }

    /** Duración de una animación de Aurora: un 40 % más larga en pantallas lentas para que se aprecie. */
    static long dur(long ms) { return slowScreen() ? ms * 7 / 5 : ms; }

    /**
     * Arranca las animaciones después del primer cuadro del inicio nuevo (el más pesado: armar las vistas y pedir el
     * mapa). Si arrancan antes, en pantallas lentas ese cuadro se come el comienzo y parecen un salto.
     */
    void afterFirstFrame(final Runnable r) {
        final View b = act.board;
        if (b == null) { r.run(); return; }
        b.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                b.getViewTreeObserver().removeOnPreDrawListener(this);
                b.post(r);
                return true;
            }
        });
    }

    /**
     * Entrar a «Solo mapa» (pedido de Andrés: sin desvanecer todo): la hora y las tarjetas se van hacia arriba una tras
     * otra, en el orden contrario al de volver, y el mapa sube hasta arriba. Las tarjetas que se van son fotos de las
     * de antes (el inicio nuevo ya está armado debajo); el mapa sube dentro de su marco con el borde de abajo quieto.
     */
    void enterMapOnly() {
        final List<View> heads = new ArrayList<View>(act.premHeadViews);
        final List<Bitmap> shots = new ArrayList<Bitmap>();
        final List<int[]> boxes = new ArrayList<int[]>();
        for (View v : heads) {
            try {
                if (v.getWidth() <= 0 || v.getHeight() <= 0) continue;
                Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
                v.draw(new android.graphics.Canvas(b));
                shots.add(b);
                boxes.add(new int[]{v.getLeft(), v.getTop(), v.getWidth(), v.getHeight()});
            } catch (Throwable ignored) { Guard.soft(ignored); }
        }
        final boolean cobT = Prem.cob();
        final float rise = cobT ? (act.cobTempH > 0 ? (act.cobTempH + 8) * act.s : 0) : act.premWide ? 0 : (act.premHeadH + 12) * act.s;
        final boolean vert = act.vertical;
        act.mapOnly = true;
        act.prefs.edit().putBoolean("prem_map_only", true).apply();
        act.rebuild();
        final android.view.animation.DecelerateInterpolator dec = new android.view.animation.DecelerateInterpolator(1.6f);
        final android.view.animation.AccelerateInterpolator acc = new android.view.animation.AccelerateInterpolator(1.2f);
        final int n = shots.size();
        final List<ImageView> leaving = new ArrayList<ImageView>();
        final List<Integer> dirs = new ArrayList<Integer>();
        for (int i = n - 1; i >= 0; i--) {
            final Bitmap b = shots.get(i);
            int[] bx = boxes.get(i);
            final ImageView iv = new ImageView(act);
            iv.setImageBitmap(b);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(bx[2], bx[3]);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.leftMargin = bx[0];
            lp.topMargin = bx[1];
            // Aurora: debajo de todo (el mapa que sube las tapa). Cobalto: encima, y se van hacia los lados dejando
            // ver el mapa que ya ocupa todo
            if (cobT) act.board.addView(iv, lp); else act.board.addView(iv, 0, lp);
            iv.setTag(b);
            dirs.add(i == 0 || !cobT ? 0 : vert ? 2 : 1);
            leaving.add(iv);
        }
        // estado inicial ya puesto (el primer cuadro se ve como antes); las animaciones arrancan después de él
        if (act.mapCardView != null && rise > 0) act.mapCardView.setTranslationY(rise);
        if (act.premTopRow != null && !cobT) act.premTopRow.setAlpha(0f);   // Cobalto: la hora ya estaba arriba
        final View mapV = act.mapCardView, topV = cobT ? null : act.premTopRow;
        afterFirstFrame(new Runnable() { public void run() {
            for (int j = 0; j < leaving.size(); j++) {
                final ImageView iv = leaving.get(j);
                final Bitmap b = (Bitmap) iv.getTag();
                int dir = dirs.get(j);
                android.view.ViewPropertyAnimator an = iv.animate().alpha(0f);
                if (dir == 1) an.translationX(48 * act.s); else if (dir == 2) an.translationY(48 * act.s); else an.translationY(-36 * act.s);
                an.setStartDelay(dur(45L * j)).setDuration(dur(300)).setInterpolator(acc)
                    .withLayer().withEndAction(new Runnable() { public void run() {
                        if (iv.getParent() instanceof ViewGroup) ((ViewGroup) iv.getParent()).removeView(iv);
                        iv.setImageDrawable(null);
                        b.recycle();
                    }});
            }
            // el mapa sube por encima de las tarjetas (que quedaron debajo) dentro de su marco
            if (mapV != null && rise > 0 && mapV == act.mapCardView) slideMap(mapV, rise, dec, dur(40), dur(420), null);
            // la hora pequeña de arriba aparece cuando la grande ya se fue (sin dos horas a la vez)
            if (topV != null) topV.animate().alpha(1f).setStartDelay(dur(cobT ? 0 : 200)).setDuration(dur(cobT ? 1 : 220));
        }});
    }

    void toggleMapOnly() {
        if (!Prem.mapOnlyOk()) return;   // Cobalto y Faro no tienen «Solo mapa»
        if (!act.mapOnly) { enterMapOnly(); return; }
        Bitmap snap = null;
        FrameLayout.LayoutParams olp = null;
        // Volver: solo se funde la barra de arriba (hora chica → saludo). Antes era una foto del inicio entero que
        // bajaba al desvanecerse, y por eso la barra de apps salía duplicada un instante. La barra no se toca.
        try {
            int sh = Math.min(act.board != null ? act.board.getHeight() : 0, (int) ((act.premHeadY - 4) * act.s));
            if (act.board != null && act.board.getWidth() > 0 && sh > 0) {
                snap = Bitmap.createBitmap(act.board.getWidth(), sh, Bitmap.Config.ARGB_8888);
                act.board.draw(new android.graphics.Canvas(snap));
                olp = new FrameLayout.LayoutParams(act.board.getWidth(), sh);
                olp.gravity = Gravity.TOP | Gravity.LEFT;
            }
        } catch (Throwable e) { if (snap != null) snap.recycle(); snap = null; }
        act.mapOnly = !act.mapOnly;
        act.prefs.edit().putBoolean("prem_map_only", act.mapOnly).apply();
        act.rebuild();
        final Bitmap shot = olp != null ? snap : null;
        final ImageView ov = new ImageView(act);
        if (shot != null) {
            ov.setImageBitmap(shot);
            ov.setScaleType(ImageView.ScaleType.MATRIX);
            act.board.addView(ov, olp);
        }
        final android.view.animation.DecelerateInterpolator dec = new android.view.animation.DecelerateInterpolator(1.6f);
        // estado inicial (lo que se ve en el primer cuadro del inicio nuevo)
        final List<View> heads = new ArrayList<View>(act.premHeadViews);
        final boolean cobT = Prem.cob();
        for (int i = 0; i < heads.size(); i++) {
            View v = heads.get(i);
            v.setAlpha(0f);
            // Cobalto: la temperatura baja desde arriba y las tarjetas entran desde el lado (desde abajo en vertical)
            if (cobT && i > 0) { if (act.vertical) v.setTranslationY(40 * act.s); else v.setTranslationX(40 * act.s); }
            else v.setTranslationY(-22 * act.s);
        }
        // al volver baja el marco del mapa completo, con todo lo de adentro: el panel de Android Auto / CarPlay
        // se mueve junto con el mapa si está abierto y sigue escondido si está plegado
        final View mv = act.mapClipView != null ? act.mapClipView : act.mapCardView;
        final float from = Prem.cob() ? -(act.cobTempH > 0 ? act.cobTempH + 8 : 0) * act.s : -act.premHeadH * 0.45f * act.s;
        if (mv != null) mv.setTranslationY(from);
        afterFirstFrame(new Runnable() { public void run() {
            if (shot != null) ov.animate().alpha(0f).setDuration(dur(240)).withEndAction(new Runnable() { public void run() {
                if (ov.getParent() instanceof ViewGroup) ((ViewGroup) ov.getParent()).removeView(ov);
                ov.setImageDrawable(null);
                shot.recycle();
            }});
            // la cabecera baja desde arriba, una tarjeta tras otra, y el mapa baja a su sitio
            int k = 0;
            for (View v : heads)
                v.animate().alpha(1f).translationX(0).translationY(0).setStartDelay(dur(60 + 45 * k++)).setDuration(dur(320)).setInterpolator(dec).withLayer();
            if (mv != null && from != 0 && (mv == act.mapClipView || mv == act.mapCardView)) slideMap(mv, from, dec, 0, dur(380), null);
        }});
    }

    /** Tema premium elegido y desbloqueado. */
    boolean premiumActive() {
        String id = act.prefs.getString("premium_theme", null);
        return id != null && premiumUnlocked(id);
    }

    /** iGARAGE (uso personal): todos los temas vienen incluidos, sin licencias ni compras. */
    boolean premiumUnlocked(String id) { return Prem.known(id); }

    /** Tarjeta translúcida con un borde fino de luz. */
    GradientDrawable glass(float r) {
        GradientDrawable d;
        if (Prem.cob()) {
            d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Cobalto.glassTop(Main.LIGHT), Cobalto.glassBottom(Main.LIGHT)});
            d.setCornerRadius(r * act.s);
        } else d = act.round(Prem.glass(Main.LIGHT), r);
        d.setStroke(Math.max(1, (int) act.s), Prem.glassEdge(Main.LIGHT));
        return d;
    }

    /** Ancho del lienzo del inicio (720 en vertical; 1024 + lo que sobre en pantallas anchas). */
    float premW() { return act.vertical ? 720 : 1024 + act.ex; }

    /** Medidas: cabecera arriba, el mapa a lo ancho (desde arriba con «Solo mapa») y la píldora abajo. */
    void premiumMetrics() {
        act.premPillH = act.noDock ? 0 : act.vertical ? 68 : 64;
        act.dockTop = act.noDock ? act.boardH : act.boardH - 16 - act.premPillH;
        act.premHeadY = 60;
        if (Prem.mirage()) { act.mirageUi.mirageMetrics(); return; }
        if (Prem.cockpit()) { act.cockpitUi.cockpitMetrics(); return; }
        if (Prem.cards()) { act.cardsUi.cardsMetrics(); return; }
        if (Prem.carb()) { act.carbonoUi.carbMetrics(); return; }
        if (Prem.faro()) { act.faroUi.faroMetrics(); return; }
        if (Prem.cob()) { act.cobaltoUi.cobaltoMetrics(); return; }
        if (act.mapOnly) act.premHeadH = 0;
        else if (act.vertical) act.premHeadH = 92 + 8 + (act.shortVertical ? 150 : 172);
        else act.premHeadH = 150;
        act.mapX = 16;
        act.mapW = premW() - 32;
        act.mapY = act.mapOnly ? act.premHeadY : act.premHeadY + act.premHeadH + 12;
        act.premWide = !act.vertical && !act.mapOnly && act.ex >= 380;
        if (act.premWide) {
            act.premColW = 372 + Math.min(120, (act.ex - 380) / 3f);
            act.mapX = 16 + act.premColW + 12;
            act.mapW = premW() - 32 - act.premColW - 12;
            act.mapY = act.premHeadY;
        }
        act.mapH = Math.max(120, act.dockTop - (act.noDock ? 16 : 12) - act.mapY);
        act.cardH = act.mapH; act.rowY = act.mapY; act.insL = act.insR = 0;
        act.carX = act.audX = 16; act.audW = 248;
    }

    void buildPremium() {
        act.carCard = null; act.mapGauge = null; act.mapGaugeBox = null; act.carGauge = null; act.chipTv = null; act.carDataTv = null;
        act.faroGauge = null; act.faroBar = null; act.faroWxIc = null; act.faroMaintBox = null; act.faroPillTv = null; act.carbMaintBox = null; act.carbRpm = null;
        if (Prem.mirage()) { act.mirageUi.buildMirage(); act.setGps(false, 0); return; }
        if (Prem.cockpit()) { act.cockpitUi.buildCockpit(); act.setGps(false, 0); return; }
        if (Prem.cards()) { act.cardsUi.buildCards(); act.setGps(false, 0); return; }
        if (Prem.carb()) { act.carbonoUi.buildCarbono(); act.setGps(false, 0); return; }
        if (Prem.faro()) { act.faroUi.buildFaro(); act.setGps(false, 0); return; }
        act.carbonoUi.buildPremiumTop();
        act.tarjetas.buildAaCard();
        if (act.mapOnly) act.carbonoUi.premiumDetached();
        else if (Prem.cob()) act.cobaltoUi.buildCobalto();
        else act.carbonoUi.buildPremiumHeader();
        if (!act.noDock) act.carbonoUi.buildPremiumDock();
        act.setGps(false, 0);
    }
}
