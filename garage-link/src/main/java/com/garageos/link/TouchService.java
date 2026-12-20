package com.garageos.link;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Path;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Control táctil desde la pantalla del carro. Solo hace gestos (no lee la pantalla). Cada toque llega con x e y de 0 a 1
 * dentro del video; aquí se pasa a píxeles reales del celular.
 *
 * Android 8+: el dedo se sigue en vivo con trazos encadenados (continueStroke), así se puede arrastrar el mapa.
 * Android 7: el gesto se arma completo y se hace al levantar el dedo (toques, deslizar y mantener presionado).
 */
public final class TouchService extends AccessibilityService {

    private static volatile TouchService instance;
    private static Runnable onChange;

    private final Object lock = new Object();
    private Path path;                 // Android 7: el trazo entero
    private long downAt;
    private float lastX, lastY;
    private GestureDescription.StrokeDescription stroke;   // Android 8+: el trazo en curso
    private long strokeAt;

    static boolean active() { return instance != null; }

    static void setOnChange(Runnable r) { onChange = r; }

    static boolean enabledInSettings(Context c) {
        String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return list != null && list.contains(c.getPackageName() + "/");
    }

    static TouchService get() { return instance; }

    @Override protected void onServiceConnected() {
        instance = this;
        Runnable r = onChange;
        if (r != null) r.run();
    }

    @Override public boolean onUnbind(android.content.Intent intent) {
        if (instance == this) instance = null;
        Runnable r = onChange;
        if (r != null) r.run();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    /** Botones del sistema: Atrás, Inicio, Recientes. */
    void key(int k) {
        int action = k == Wire.K_BACK ? GLOBAL_ACTION_BACK : k == Wire.K_HOME ? GLOBAL_ACTION_HOME
                : k == Wire.K_RECENTS ? GLOBAL_ACTION_RECENTS : -1;
        if (action >= 0) performGlobalAction(action);
    }

    /** nx, ny de 0 a 1 dentro de la pantalla del celular tal como está ahora. */
    void touch(int action, float nx, float ny) {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        float x = Math.max(0, Math.min(m.widthPixels - 1, nx * m.widthPixels));
        float y = Math.max(0, Math.min(m.heightPixels - 1, ny * m.heightPixels));
        if (Build.VERSION.SDK_INT >= 26) live(action, x, y);
        else whole(action, x, y);
    }

    // ── Android 8+: trazos encadenados ──

    private void live(int action, float x, float y) {
        synchronized (lock) {
            long now = SystemClock.uptimeMillis();
            if (action == Wire.T_DOWN) {
                Path p = new Path();
                p.moveTo(x, y);
                p.lineTo(x, y);
                stroke = new GestureDescription.StrokeDescription(p, 0, 1, true);
                strokeAt = now;
                lastX = x; lastY = y;
                dispatch(stroke);
            } else if (stroke != null && (action == Wire.T_MOVE || action == Wire.T_UP)) {
                Path p = new Path();
                p.moveTo(lastX, lastY);
                p.lineTo(x, y);
                long dur = Math.max(1, Math.min(250, now - strokeAt));
                boolean more = action == Wire.T_MOVE;
                try {
                    stroke = stroke.continueStroke(p, 0, dur, more);
                    dispatch(stroke);
                } catch (IllegalStateException | IllegalArgumentException e) {
                    stroke = null;
                }
                strokeAt = now;
                lastX = x; lastY = y;
                if (!more) stroke = null;
            } else if (action == Wire.T_CANCEL) {
                stroke = null;
            }
        }
    }

    // ── Android 7: el gesto completo al levantar el dedo ──

    private void whole(int action, float x, float y) {
        synchronized (lock) {
            if (action == Wire.T_DOWN) {
                path = new Path();
                path.moveTo(x, y);
                downAt = SystemClock.uptimeMillis();
                lastX = x; lastY = y;
            } else if (path != null && action == Wire.T_MOVE) {
                path.lineTo(x, y);
                lastX = x; lastY = y;
            } else if (path != null && action == Wire.T_UP) {
                path.lineTo(x, y);
                long dur = Math.max(1, Math.min(GestureDescription.getMaxGestureDuration() - 1, SystemClock.uptimeMillis() - downAt));
                dispatch(new GestureDescription.StrokeDescription(path, 0, dur));
                path = null;
            } else if (action == Wire.T_CANCEL) {
                path = null;
            }
        }
    }

    private void dispatch(GestureDescription.StrokeDescription s) {
        try {
            dispatchGesture(new GestureDescription.Builder().addStroke(s).build(), null, null);
        } catch (Exception ignored) { }
    }
}
