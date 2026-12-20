package com.garageos.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * iGARAGE · temas propios. El diseño se hace en la app aparte «iGarage Studio» (módulo temas/), que envía el tema a
 * {@link ThemeImport}; también se puede importar un archivo .json con el selector de Android. El tema queda en las
 * preferencias ({@link Custom#PREF}) y se aplica como «Tema propio».
 */
final class ThemeStudio {
    private ThemeStudio() { }

    static final int REQ_OPEN = 93;
    /** Tope del archivo: un tema pesa ~3 KB; algo enorme no es un tema. */
    private static final int MAX = 768 * 1024;   // 1.3: con imagen de fondo (JPEG en base64) pesa más

    /** Valida y guarda el JSON. Devuelve null si quedó guardado, o el motivo en español. */
    static String store(SharedPreferences prefs, String json) {
        if (json == null || json.length() > MAX) return "archivo vacío o demasiado grande";
        String bad = ThemeCheck.check(json);   // 1.12.13: explica qué está mal (línea y columna, campo, cuadros encimados…)
        if (bad != null) return bad;
        try {
            Custom.parse(json);
        } catch (Exception e) {
            return "no es un tema de iGARAGE";   // el que había sigue igual (parse no cambia nada si falla)
        }
        prefs.edit().putString(Custom.PREF, json.trim()).apply();
        return null;
    }

    /** El paquete de la app «iGarage Studio» (el diseñador, una APK aparte firmada con la misma llave). */
    static final String DESIGNER = "com.igarage.studio";

    /** Abre iGarage Studio. Devuelve false si no está instalada. */
    static boolean open(Activity a) {
        try {
            Intent i = a.getPackageManager().getLaunchIntentForPackage(DESIGNER);
            if (i == null) return false;
            a.startActivity(i);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Selector de archivos de Android (4.4+) para importar un tema .json. */
    static boolean pick(Activity a) {
        if (Main.SDK < 19) return false;
        Intent i = new Intent("android.intent.action.OPEN_DOCUMENT");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");   // muchos gestores no marcan .json como application/json
        try {
            a.startActivityForResult(i, REQ_OPEN);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** El archivo elegido: lo lee, lo valida y lo guarda. Devuelve null si quedó guardado, o el motivo. */
    static String picked(Activity a, SharedPreferences prefs, Uri uri) {
        InputStream in = null;
        try {
            in = a.getContentResolver().openInputStream(uri);
            if (in == null) return "no se pudo abrir el archivo";
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > MAX) return "archivo vacío o demasiado grande";
            }
            return store(prefs, bo.toString("UTF-8"));
        } catch (Throwable e) {
            return "no se pudo abrir el archivo";
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }
}
