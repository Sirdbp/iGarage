package com.garageos.temas;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.Charset;

/**
 * iGarage Studio: el diseñador de temas de iGARAGE. Muestra la página assets/index.html (la misma que funciona en el
 * navegador del PC) y le da tres cosas de Android: enviar el tema a iGARAGE, guardarlo como archivo .json con el
 * selector de Android y copiarlo. El envío abre com.garageos.launcher.ThemeImport de iGARAGE, que solo acepta
 * apps firmadas con su misma llave.
 */
public class Disenador extends Activity {
    private static final int REQ_SEND = 1, REQ_SAVE = 2, REQ_FILE = 3;
    private static final String[] TARGETS = {"com.igarage.launcher", "com.igarage.launcher.debug"};
    private static final String IMPORT = "com.garageos.launcher.ThemeImport";
    private WebView web;
    private String pendingJson;
    private ValueCallback<Uri[]> fileCb;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // compilación de prueba: la página se puede revisar desde chrome://inspect y sus errores van al logcat
        boolean dbg = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (dbg) WebView.setWebContentsDebuggingEnabled(true);
        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);   // el borrador queda guardado entre aperturas
        ws.setAllowFileAccess(true);     // solo para leer la página de assets
        web.addJavascriptInterface(new Bridge(), "GarageOS");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage m) {
                if (dbg) android.util.Log.i("GarageTemas", m.messageLevel() + " " + m.message() + " @" + m.lineNumber());
                return true;
            }

            // «Abrir archivo» de la página: el selector de Android
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try { startActivityForResult(i, REQ_FILE); } catch (ActivityNotFoundException e) { fileCb = null; return false; }
                return true;
            }
        });
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    private void say(final String msg) {
        runOnUiThread(new Runnable() { public void run() {
            if (web != null) web.evaluateJavascript("window.garageResult && garageResult(" + org.json.JSONObject.quote(msg) + ")", null);
        }});
    }

    final class Bridge {
        @JavascriptInterface public void send(final String json) {
            runOnUiThread(new Runnable() { public void run() { sendToGarage(json); } });
        }

        @JavascriptInterface public void exportFile(final String json, final String name) {
            runOnUiThread(new Runnable() { public void run() {
                pendingJson = json;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, name);
                try { startActivityForResult(i, REQ_SAVE); } catch (ActivityNotFoundException e) { say("Este Android no tiene selector de archivos"); }
            }});
        }

        @JavascriptInterface public void copy(String text) {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Tema de iGARAGE", text));
        }

        /** 1.3: el texto del portapapeles (botón «Pegar» de la pestaña JSON). */
        @JavascriptInterface public String paste() {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) return null;
            CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(Disenador.this);
            return t == null ? null : t.toString();
        }

        /** 1.3: las apps instaladas (para «abrir una app» en los gestos de un cuadro): [{pkg, label}] por nombre. */
        @JavascriptInterface public String apps() {
            android.content.pm.PackageManager pm = getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.TreeMap<String, String> m = new java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(i, 0)) {
                String p = r.activityInfo.packageName;
                if (p.startsWith("com.garageos.")) continue;
                m.put(String.valueOf(r.loadLabel(pm)) + "\u0000" + p, p);
            }
            org.json.JSONArray a = new org.json.JSONArray();
            try {
                for (java.util.Map.Entry<String, String> e : m.entrySet())
                    a.put(new org.json.JSONObject().put("pkg", e.getValue()).put("label", e.getKey().substring(0, e.getKey().indexOf('\u0000'))));
            } catch (org.json.JSONException ignored) { }
            return a.toString();
        }
    }

    private void sendToGarage(String json) {
        for (String pkg : TARGETS) {
            Intent i = new Intent("com.garageos.launcher.APLICAR_TEMA");
            i.setComponent(new ComponentName(pkg, IMPORT));
            i.putExtra("tema_json", json);
            try {
                startActivityForResult(i, REQ_SEND);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        say("No encontré iGARAGE. Instala o actualiza iGARAGE, o guarda el .json e impórtalo.");
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE) {
            if (fileCb != null) fileCb.onReceiveValue(res == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
            fileCb = null;
        } else if (req == REQ_SEND) {
            String err = data != null ? data.getStringExtra("error") : null;
            if (res == RESULT_OK) {
                Toast.makeText(this, "Tema enviado a iGARAGE", Toast.LENGTH_SHORT).show();
                say("Tema aplicado en iGARAGE");
            } else say(err != null ? "iGARAGE no lo aceptó: " + err : "Envío cancelado");
        } else if (req == REQ_SAVE) {
            String json = pendingJson;
            pendingJson = null;
            if (res != RESULT_OK || data == null || data.getData() == null || json == null) return;
            OutputStream out = null;
            try {
                out = getContentResolver().openOutputStream(data.getData());
                out.write(json.getBytes(Charset.forName("UTF-8")));
                say("Archivo guardado");
            } catch (Exception e) {
                say("No se pudo guardar el archivo");
            } finally {
                try { if (out != null) out.close(); } catch (Exception ignored) { }
            }
        }
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
