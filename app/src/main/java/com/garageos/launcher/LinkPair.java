package com.garageos.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Celulares vinculados a iGarage Connect. La primera vez que un celular se conecta, esta pantalla y el celular muestran el
 * mismo código de 6 cifras y aquí se toca «Permitir». Desde ahí se recuerda la huella de la llave de ese celular.
 */
final class LinkPair {
    private LinkPair() { }

    static final int WAIT_MS = 60000;
    private static final String PREFS = "garage_link";
    private static final String KEY = "phones";

    private static final Object lock = new Object();
    private static CountDownLatch waiting;
    private static boolean answer;

    static boolean known(Context c, String fp) {
        return fp.length() > 0 && prefs(c).getStringSet(KEY, new HashSet<String>()).contains(fp);
    }

    static void remember(Context c, String fp, String device) {
        Set<String> s = new HashSet<String>(prefs(c).getStringSet(KEY, new HashSet<String>()));
        s.add(fp);
        prefs(c).edit().putStringSet(KEY, s).putString("name_" + fp, device).apply();
        Guard.log("Link: celular vinculado " + device);
    }

    static int count(Context c) { return prefs(c).getStringSet(KEY, new HashSet<String>()).size(); }

    /** Olvida todos los celulares vinculados (cada uno tendrá que volver a vincularse con el código). */
    static void forgetAll(Context c) { prefs(c).edit().clear().apply(); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** Muestra la pregunta en la pantalla y espera la respuesta (hasta WAIT_MS). Se llama desde el hilo de la sesión. */
    static boolean ask(Context c, String device, String code) {
        CountDownLatch l = new CountDownLatch(1);
        synchronized (lock) { waiting = l; answer = false; }
        try {
            Intent i = new Intent(c, Ask.class).putExtra("device", device).putExtra("code", code)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            c.startActivity(i);
            l.await(WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            Guard.log("Link: no se pudo preguntar por el celular " + t);
        }
        synchronized (lock) {
            boolean ok = waiting == l && answer;
            if (waiting == l) waiting = null;
            return ok;
        }
    }

    static void reply(boolean ok) {
        synchronized (lock) {
            if (waiting == null) return;
            answer = ok;
            waiting.countDown();
        }
    }

    static boolean pending() { synchronized (lock) { return waiting != null; } }

    /** La pregunta «¿Permitir este celular?» encima de lo que haya en la pantalla. */
    public static final class Ask extends Activity {
        private boolean answered;

        @Override protected void onCreate(Bundle b) {
            super.onCreate(b);
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            float d = getResources().getDisplayMetrics().density;
            int p = Math.round(24 * d);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(p, p, p, p);
            box.setBackgroundColor(0xFF10141C);

            TextView title = new TextView(this);
            title.setText(I18n.t("Vincular celular con iGarage Connect"));
            title.setTextColor(Color.WHITE);
            title.setTextSize(22);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            box.addView(title);

            TextView msg = new TextView(this);
            msg.setText(I18n.t("Revisa que el celular muestre este mismo código:") + "\n" + getIntent().getStringExtra("device"));
            msg.setTextColor(0xFFC8D0DC);
            msg.setTextSize(16);
            msg.setPadding(0, Math.round(10 * d), 0, 0);
            box.addView(msg);

            String code = getIntent().getStringExtra("code");
            TextView big = new TextView(this);
            big.setText(code == null ? "" : code.substring(0, 3) + " " + code.substring(3));
            big.setTextColor(0xFF7FB8FF);
            big.setTextSize(44);
            big.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            big.setGravity(Gravity.CENTER);
            big.setPadding(0, Math.round(14 * d), 0, Math.round(14 * d));
            box.addView(big);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button no = new Button(this);
            no.setText(I18n.t("Rechazar"));
            no.setOnClickListener(v -> done(false));
            Button yes = new Button(this);
            yes.setText(I18n.t("Permitir"));
            yes.setOnClickListener(v -> done(true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            row.addView(no, lp);
            row.addView(yes, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            box.addView(row);
            setContentView(box);
            setFinishOnTouchOutside(false);
            box.postDelayed(this::finish, WAIT_MS);
        }

        private void done(boolean ok) {
            answered = true;
            reply(ok);
            finish();
        }

        @Override public void onBackPressed() { done(false); }

        @Override protected void onDestroy() {
            if (!answered) reply(false);
            super.onDestroy();
        }
    }
}
