package com.garageos.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.view.KeyEvent;

/**
 * Macro de encendido: la pantalla del carro recibe energía por cable solo con el vehículo encendido, así que
 * «cable conectado» se lee como encendido y «cable desconectado» como apagado. Viene activada desde el primer
 * arranque (Ajustes → Tu vehículo → Encendido del vehículo).
 *
 * Al dar arranque el voltaje cae un momento y el cable «se suelta» un segundo: el apagado solo cuenta si sigue
 * sin energía unos segundos después, y el encendido espera a que la energía se estabilice.
 */
final class Encendido {
    final Main act;
    /** null = aún no se sabe. */
    Boolean on;
    private BroadcastReceiver rx;
    private Boolean pending;

    Encendido(Main act) { this.act = act; }

    boolean enabled() { return act.prefs.getBoolean("ign_power", true); }
    boolean voiceOn() { return act.prefs.getBoolean("ign_voice", true); }
    boolean pauseOn() { return act.prefs.getBoolean("ign_pause", true); }

    static boolean plugged(Context c) {
        try {
            Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        } catch (Throwable e) { return true; }
    }

    /** Al iniciar iGARAGE: lee el estado del cable y empieza a escuchar los cambios. */
    void start() {
        on = plugged(act);
        if (rx != null) return;
        rx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                change(Intent.ACTION_POWER_CONNECTED.equals(i.getAction()), false);
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        try { act.registerReceiver(rx, f); } catch (Throwable e) { rx = null; }
    }

    void stop() {
        act.h.removeCallbacks(settle);
        try { if (rx != null) act.unregisterReceiver(rx); } catch (Throwable ignored) { Guard.soft(ignored); }
        rx = null;
    }

    private final Runnable settle = new Runnable() { public void run() {
        Boolean want = pending;
        pending = null;
        if (want == null) return;
        boolean now = plugged(act);
        if (now != want) return;          // fue un corte del arranque: nada cambió
        apply(now, false);
    }};

    /** test = gancho de prueba: aplica sin esperar ni volver a leer el cable. */
    void change(boolean connected, boolean test) {
        act.h.removeCallbacks(settle);
        if (test) { pending = null; apply(connected, true); return; }
        pending = connected;
        act.h.postDelayed(settle, connected ? 1500 : 5000);
    }

    private void apply(boolean now, boolean force) {
        if (!force && on != null && on == now) return;
        on = now;
        if (!enabled()) return;
        if (now) {
            if (voiceOn()) act.voz().announce("Vehículo encendido");
            if (act.bienvenida.welcomeOn()) act.bienvenida.showWelcome(-1);
            act.bienvenida.runBootApp(2500);
        } else {
            if (pauseOn()) act.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            if (voiceOn()) act.voz().announce("Vehículo apagado. Hasta pronto");
        }
        act.somnolencia.update();
    }

    /** Para Ajustes. */
    String stateLabel() {
        if (on == null) return "Sin leer";
        return on ? "Encendido (con energía)" : "Apagado (sin energía)";
    }

    /** ¿Está el vehículo encendido? Sin la macro se da por encendido. */
    boolean vehicleOn() { return !enabled() || on == null || on; }
}
