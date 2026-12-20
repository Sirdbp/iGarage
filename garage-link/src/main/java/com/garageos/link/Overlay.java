package com.garageos.link;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Una ventana invisible de 1×1 encima de todo (permiso «Mostrar sobre otras apps»). Sirve para dos cosas:
 * forzar el celular a horizontal cuando lo piden desde el carro y mantener la pantalla encendida mientras transmite.
 */
final class Overlay {
    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private View view;
    private boolean landscape, keepOn;

    Overlay(Context c) { app = c.getApplicationContext(); }

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    boolean landscape() { return landscape && view != null; }

    void set(boolean landscape, boolean keepOn) {
        this.landscape = landscape;
        this.keepOn = keepOn;
        main.post(this::apply);
    }

    void remove() {
        landscape = false;
        keepOn = false;
        main.post(this::apply);
    }

    private void apply() {
        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        boolean need = (landscape || keepOn) && allowed(app);
        if (!need) {
            if (view != null) { try { wm.removeView(view); } catch (Exception ignored) { } view = null; }
            return;
        }
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(1, 1,
                android.os.Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | (keepOn ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0),
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.screenOrientation = landscape ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        try {
            if (view == null) {
                view = new View(app);
                wm.addView(view, lp);
            } else {
                wm.updateViewLayout(view, lp);
            }
        } catch (Exception e) {
            view = null;
        }
    }
}
