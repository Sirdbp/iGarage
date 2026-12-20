package com.garageos.launcher;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PointF;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.media.AudioManager;
import android.media.FaceDetector;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayDeque;

/**
 * Seguridad vial: vigila con la cámara frontal si el conductor se está durmiendo y le pide detenerse a descansar
 * o cambiar de conductor.
 *
 * Todo se calcula en la pantalla, sin internet, y no se guarda ninguna imagen. Cada ~200 ms se toma un cuadro
 * pequeño en gris, Android encuentra la cara y la distancia entre los ojos (FaceDetector, presente desde
 * Android 1) y se mide cuánto contraste oscuro hay en cada ojo: abierto se ven el iris y la pupila; cerrado, el
 * párpado liso. Los primeros segundos aprende cómo se ven los ojos abiertos de este conductor.
 *
 * Alerta si los ojos siguen cerrados más de 1,6 s seguidos, o si en el último minuto estuvieron cerrados más del
 * 30 % del tiempo (PERCLOS). Es una ayuda, no un dispositivo médico: no detecta todos los casos.
 *
 * Android 9 no deja usar la cámara a una app que no está a la vista: solo vigila mientras se ve iGARAGE.
 */
final class Somnolencia implements Camera.PreviewCallback {
    static final int REQ_CAMERA = 95;
    private static final long STEP_MS = 200, CLOSED_MS = 1600, WINDOW_MS = 60000;

    final Main act;
    private HandlerThread th;
    private Handler bg;
    private Camera cam;
    private SurfaceTexture tex;
    private int pw, ph, rot;
    private byte[] buf;
    private long lastStep;
    private boolean visible;

    // análisis (solo en el hilo de la cámara)
    private int[] gray = new int[0];
    private short[] px565 = new short[0];
    private Bitmap bmp;
    private FaceDetector fd;
    private int fdW, fdH;
    private final FaceDetector.Face[] faces = new FaceDetector.Face[1];
    private final PointF mid = new PointF(), lastMid = new PointF();
    private float lastD;
    private long lastFace;
    private int misses;
    private float base = -1, calibSum;
    private int calibN;
    private long closedSince;
    private final ArrayDeque<long[]> window = new ArrayDeque<long[]>();

    // estado para Ajustes y la alerta
    volatile String status = "Apagada";
    volatile float lastScore = -1;
    private long snoozeUntil;
    private Dialog alert;

    Somnolencia(Main act) { this.act = act; }

    boolean enabled() { return act.prefs.getBoolean("drowsy_on", false); }

    boolean hasCamera() {
        try {
            Camera.CameraInfo ci = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, ci);
                if (ci.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) return true;
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return false;
    }

    boolean permitted() { return Modern.hasPermissions(act, android.Manifest.permission.CAMERA); }

    /** Desde Ajustes: activa o apaga (pide el permiso de la cámara si falta). */
    void setEnabled(boolean on) {
        if (on && !permitted()) { Modern.requestPermissions(act, REQ_CAMERA, android.Manifest.permission.CAMERA); return; }
        act.prefs.edit().putBoolean("drowsy_on", on).apply();
        if (on) recalibrate();
        update();
    }

    void onPermission(boolean granted) {
        if (granted) setEnabled(true);
        else act.toast("Sin permiso de la cámara no se puede vigilar el sueño");
        if (act.settingsView != null) act.showSettings(act.settingsCat);
    }

    void onResume() { visible = true; update(); }
    void onPause() { visible = false; update(); }

    /** Enciende o apaga la cámara según los ajustes, el encendido del vehículo y si iGARAGE está a la vista. */
    void update() {
        boolean want = enabled() && visible && permitted() && act.encendido.vehicleOn();
        if (want) { open(); return; }
        close(!enabled() ? "Apagada" : !permitted() ? "Falta el permiso de la cámara"
            : !visible ? "En pausa: iGARAGE no está a la vista" : "En pausa: vehículo apagado");
    }

    /** Nuevo conductor: vuelve a aprender sus ojos abiertos. */
    void recalibrate() {
        final Handler b = bg;
        Runnable r = new Runnable() { public void run() {
            base = -1; calibN = 0; calibSum = 0; closedSince = 0; window.clear();
        }};
        if (b != null) b.post(r); else r.run();
    }

    private void open() {
        if (th != null) return;
        status = "Iniciando la cámara…";
        th = new HandlerThread("somnolencia");
        th.start();
        bg = new Handler(th.getLooper());
        bg.post(new Runnable() { public void run() {
            try {
                int id = -1;
                Camera.CameraInfo ci = new Camera.CameraInfo();
                for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                    Camera.getCameraInfo(i, ci);
                    if (ci.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) { id = i; break; }
                }
                if (id < 0) { status = "Esta pantalla no tiene cámara frontal"; return; }
                Camera.getCameraInfo(id, ci);
                cam = Camera.open(id);
                Camera.Parameters p = cam.getParameters();
                Camera.Size best = null;
                for (Camera.Size s : p.getSupportedPreviewSizes()) {
                    if (s.width < 320 || s.height < 240) continue;
                    if (best == null || s.width * s.height < best.width * best.height) best = s;
                }
                if (best != null) p.setPreviewSize(best.width, best.height);
                p.setPreviewFormat(android.graphics.ImageFormat.NV21);
                cam.setParameters(p);
                Camera.Size s = cam.getParameters().getPreviewSize();
                pw = s.width; ph = s.height;
                int deg = 0;
                try {
                    int r = ((WindowManager) act.getSystemService(android.content.Context.WINDOW_SERVICE)).getDefaultDisplay().getRotation();
                    deg = r * 90;
                } catch (Throwable ignored) { Guard.soft(ignored); }
                rot = (ci.orientation + deg) % 360;     // cámara frontal: así queda la cara derecha
                tex = new SurfaceTexture(10);
                cam.setPreviewTexture(tex);
                buf = new byte[pw * ph * 3 / 2];
                cam.addCallbackBuffer(buf);
                cam.setPreviewCallbackWithBuffer(Somnolencia.this);
                cam.startPreview();
                status = "Aprendiendo tus ojos abiertos: mira al frente";
                android.util.Log.i("GarageSueno", "cámara " + id + " " + pw + "x" + ph + " giro " + rot);
            } catch (Throwable e) {
                status = "No se pudo abrir la cámara";
                android.util.Log.w("GarageSueno", "cámara", e);
                releaseCam();
            }
        }});
    }

    private void close(String why) {
        if (why != null) status = why;
        final HandlerThread t = th;
        th = null;
        if (t == null) return;
        bg.post(new Runnable() { public void run() { releaseCam(); t.quit(); } });
        bg = null;
    }

    private void releaseCam() {
        try { if (cam != null) { cam.setPreviewCallbackWithBuffer(null); cam.stopPreview(); cam.release(); } }
        catch (Throwable ignored) { Guard.soft(ignored); }
        cam = null;
        try { if (tex != null) tex.release(); } catch (Throwable ignored) { Guard.soft(ignored); }
        tex = null;
    }

    @Override public void onPreviewFrame(byte[] data, Camera c) {
        long now = SystemClock.uptimeMillis();
        try {
            if (now - lastStep >= STEP_MS && data != null) {
                lastStep = now;
                analyze(data, now);
            }
        } catch (Throwable e) { Guard.soft(e); }
        try { if (cam != null) cam.addCallbackBuffer(data); } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    /** Un cuadro: cara, ojos, abiertos o cerrados, y si toca alertar. */
    private void analyze(byte[] nv21, long now) {
        // 1) gris a la mitad del tamaño, girado para que la cara quede derecha
        int sw = pw / 2, sh = ph / 2;
        boolean swap = rot == 90 || rot == 270;
        int W = (swap ? sh : sw) & ~1, H = swap ? sw : sh;
        if (gray.length != W * H) { gray = new int[W * H]; px565 = new short[W * H]; }
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int sx, sy;
                switch (rot) {
                    case 90: sx = y; sy = sh - 1 - x; break;
                    case 180: sx = sw - 1 - x; sy = sh - 1 - y; break;
                    case 270: sx = sw - 1 - y; sy = x; break;
                    default: sx = x; sy = y;
                }
                int g = nv21[(sy * 2) * pw + sx * 2] & 0xFF;
                gray[y * W + x] = g;
                px565[y * W + x] = (short) (((g >> 3) << 11) | ((g >> 2) << 5) | (g >> 3));
            }
        }
        if (bmp == null || bmp.getWidth() != W || bmp.getHeight() != H) bmp = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565);
        bmp.copyPixelsFromBuffer(java.nio.ShortBuffer.wrap(px565));
        if (fd == null || fdW != W || fdH != H) { fd = new FaceDetector(W, H, 1); fdW = W; fdH = H; }

        // 2) la cara (con los ojos cerrados a veces se pierde: se sigue midiendo donde estaba hasta 2,5 s)
        float d;
        boolean fresh = fd.findFaces(bmp, faces) > 0 && faces[0].confidence() >= 0.3f;
        if (fresh) {
            faces[0].getMidPoint(mid);
            d = faces[0].eyesDistance();
            lastMid.set(mid); lastD = d; lastFace = now; misses = 0;
        } else if (lastFace > 0 && now - lastFace < 2500) {
            mid.set(lastMid); d = lastD;
        } else {
            lastScore = -1;
            closedSince = 0;
            // pantalla montada de lado o cámara con otro giro: sin cara durante 2 s, prueba el giro siguiente
            if (lastFace == 0 && ++misses % 10 == 0) { rot = (rot + 90) % 360; android.util.Log.i("GarageSueno", "pruebo giro " + rot + " · luz media " + meanGray()); }
            status = base < 0 ? "Buscando tu cara: mira al frente" : "Sin ver tu cara";
            return;
        }
        float score = eyeScore(W, H, mid.x, mid.y, d);
        lastScore = score;

        // 3) primeros segundos: cómo se ven sus ojos abiertos
        if (base < 0) {
            if (!fresh) return;
            calibSum += score; calibN++;
            status = "Aprendiendo tus ojos abiertos (" + (calibN * 100 / 15) + " %)";
            if (calibN >= 15) { base = calibSum / calibN; status = "Vigilando"; android.util.Log.i("GarageSueno", "base " + base); }
            return;
        }
        boolean closed = score < base * 0.55f;
        if (!closed && score > base * 0.8f) base = base * 0.98f + score * 0.02f;   // se adapta a la luz poco a poco

        window.addLast(new long[]{now, closed ? 1 : 0});
        while (!window.isEmpty() && now - window.peekFirst()[0] > WINDOW_MS) window.removeFirst();
        int n = window.size(), c = 0;
        for (long[] w : window) c += w[1];
        float perclos = n > 0 ? c / (float) n : 0;

        if (closed) { if (closedSince == 0) closedSince = now; } else closedSince = 0;
        long closedFor = closedSince == 0 ? 0 : now - closedSince;
        status = closed ? "Ojos cerrados" : "Vigilando · ojos abiertos";
        if (closedFor >= CLOSED_MS) trigger("ojos cerrados " + (closedFor / 100) / 10f + " s");
        else if (n >= 150 && perclos >= 0.3f) trigger("ojos cerrados el " + Math.round(perclos * 100) + " % del último minuto");
    }

    /** Contraste oscuro en las dos zonas de los ojos, relativo al brillo de la cara. */
    private float eyeScore(int W, int H, float mx, float my, float d) {
        long sum = 0; int n = 0;
        int fx0 = clamp(Math.round(mx - d), W), fx1 = clamp(Math.round(mx + d), W);
        int fy0 = clamp(Math.round(my - d * 0.4f), H), fy1 = clamp(Math.round(my + d * 1.2f), H);
        for (int y = fy0; y < fy1; y++) for (int x = fx0; x < fx1; x++) { sum += gray[y * W + x]; n++; }
        if (n == 0) return 0;
        float ref = Math.max(20, sum / (float) n), dark = ref * 0.55f;
        float total = 0;
        for (int side = -1; side <= 1; side += 2) {
            float ex = mx + side * d * 0.5f;
            int x0 = clamp(Math.round(ex - d * 0.28f), W), x1 = clamp(Math.round(ex + d * 0.28f), W);
            int y0 = clamp(Math.round(my - d * 0.16f), H), y1 = clamp(Math.round(my + d * 0.16f), H);
            int cnt = 0, dk = 0; double s = 0, s2 = 0;
            for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                int g = gray[y * W + x];
                cnt++; s += g; s2 += g * g;
                if (g < dark) dk++;
            }
            if (cnt == 0) continue;
            double m = s / cnt, sd = Math.sqrt(Math.max(0, s2 / cnt - m * m));
            total += dk / (float) cnt + 0.5f * (float) (sd / ref);
        }
        return total / 2;
    }

    /** Brillo medio del cuadro (solo para el registro: dice si la cámara ve algo o está a oscuras). */
    private int meanGray() { long t = 0; for (int g : gray) t += g; return gray.length == 0 ? -1 : (int) (t / gray.length); }

    private static int clamp(int v, int max) { return Math.max(0, Math.min(max - 1, v)); }

    private void trigger(final String why) {
        long now = SystemClock.uptimeMillis();
        if (now < snoozeUntil) return;
        snoozeUntil = now + 90000;      // no se repite enseguida mientras decide
        closedSince = 0;
        window.clear();
        android.util.Log.i("GarageSueno", "alerta: " + why);
        act.h.post(new Runnable() { public void run() { showAlert(why); } });
    }

    /** La alerta: pide detenerse a descansar o cambiar de conductor. También para «Probar la alerta». */
    void showAlert(String why) {
        if (alert != null && alert.isShowing()) return;
        final Dialog d = new Dialog(act);
        alert = d;
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        float s = act.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (22 * s);
        box.setPadding(pad, pad, pad, pad);
        GradientDrawable bgd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF5A0C10, 0xFF22070A});
        bgd.setCornerRadius(18 * s);
        bgd.setStroke((int) (2 * s), 0xFFFF4D4D);
        box.setBackground(bgd);
        TextView t = new TextView(act);
        t.setText(I18n.t("Parece que tienes sueño"));
        t.setTextColor(Color.WHITE);
        t.setTextSize(26);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView m = new TextView(act);
        m.setText(I18n.t("Por tu seguridad, detén el vehículo en un lugar seguro y descansa, o cambia de conductor."));
        m.setTextColor(0xFFFFE3E3);
        m.setTextSize(18);
        m.setGravity(Gravity.CENTER);
        m.setPadding(0, (int) (10 * s), 0, (int) (4 * s));
        box.addView(m);
        if (why != null) {
            TextView w = new TextView(act);
            w.setText(I18n.t("Detectado:") + " " + why);
            w.setTextColor(0xFFFF9C9C);
            w.setTextSize(13);
            w.setGravity(Gravity.CENTER);
            box.addView(w);
        }
        LinearLayout row = new LinearLayout(act);
        row.setPadding(0, (int) (16 * s), 0, 0);
        box.addView(row, -1, -2);
        button(row, "Buscar dónde parar", true, new Runnable() { public void run() {
            d.dismiss();
            act.carbonoUi.voiceSearchPlaces("gasolinera", "here", 0, r -> {
                if (r != null && r.startsWith("error")) act.toast("No se pudo buscar dónde parar: " + r.substring(Math.min(r.length(), 7)));
            });
        }});
        button(row, "Cambiar de conductor", false, new Runnable() { public void run() {
            d.dismiss();
            recalibrate();
            snoozeUntil = SystemClock.uptimeMillis() + 60000;
            act.voz().announce("Nuevo conductor: mira al frente unos segundos");
        }});
        button(row, "Estoy bien", false, new Runnable() { public void run() {
            d.dismiss();
            snoozeUntil = SystemClock.uptimeMillis() + 5 * 60000;
        }});
        d.setContentView(box);
        d.setCancelable(false);
        Window win = d.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            win.setLayout((int) Math.min(act.getResources().getDisplayMetrics().widthPixels * 0.9f, 720 * s), -2);
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        try { d.show(); } catch (Throwable e) { alert = null; return; }
        beep();
        act.voz().announce("Parece que tienes sueño. Detén el vehículo en un lugar seguro para descansar, o cambia de conductor.");
        // si no responde, se repite
        act.h.postDelayed(new Runnable() { public void run() {
            if (alert == d && d.isShowing()) { beep(); act.voz().announce("Por favor, detente a descansar o cambia de conductor."); act.h.postDelayed(this, 25000); }
        }}, 25000);
    }

    private void button(LinearLayout row, String label, boolean primary, final Runnable run) {
        float s = act.getResources().getDisplayMetrics().density;
        TextView b = new TextView(act);
        b.setText(I18n.t(label));
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight((int) (56 * s));
        b.setPadding((int) (8 * s), 0, (int) (8 * s), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(primary ? 0xFFD62828 : 0x33FFFFFF);
        g.setCornerRadius(14 * s);
        b.setBackground(g);
        b.setFocusable(true);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { run.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins((int) (5 * s), 0, (int) (5 * s), 0);
        row.addView(b, lp);
    }

    private void beep() {
        try {
            final ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
            tg.startTone(ToneGenerator.TONE_CDMA_HIGH_L, 900);
            act.h.postDelayed(new Runnable() { public void run() { tg.release(); } }, 1200);
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    void destroy() {
        visible = false;
        close("Apagada");
        try { if (alert != null) alert.dismiss(); } catch (Throwable ignored) { Guard.soft(ignored); }
    }
}
