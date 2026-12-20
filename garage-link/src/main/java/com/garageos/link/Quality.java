package com.garageos.link;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes de la app: calidad del video, pantalla encendida y la última pantalla. */
final class Quality {
    private Quality() { }

    static final int AUTO = 0, LOW = 1, HIGH = 2;
    static final String[] NAMES = {"Automática", "Baja", "Alta"};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("link", Context.MODE_PRIVATE); }

    static int level(Context c) { return prefs(c).getInt("quality", AUTO); }

    static void setLevel(Context c, int q) { prefs(c).edit().putInt("quality", q).apply(); }

    static boolean keepOn(Context c) { return prefs(c).getBoolean("keep_on", true); }

    static void setKeepOn(Context c, boolean on) { prefs(c).edit().putBoolean("keep_on", on).apply(); }

    /** Lado más largo del video: más bajo = más fluido en pantallas sencillas. */
    static int maxSide(Context c) {
        switch (level(c)) {
            case LOW: return 720;
            case HIGH: return 1280;
            default: return 960;
        }
    }

    /** Bits por segundo según tamaño y ritmo (unos 0,1 bits por píxel por cuadro, más en Alta). */
    static int bitrate(Context c, int w, int h, int fps) {
        double bpp = level(c) == HIGH ? 0.14 : level(c) == LOW ? 0.07 : 0.1;
        int b = (int) (w * h * fps * bpp);
        return Math.max(800_000, Math.min(8_000_000, b));
    }
}
