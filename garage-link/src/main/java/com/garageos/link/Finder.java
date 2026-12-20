package com.garageos.link;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Busca pantallas con iGARAGE en la red local: pregunta por difusión y escucha los avisos que mandan cada 2 s. */
final class Finder {

    static final class Screen {
        final String host, name, id;
        final int port;
        long seen;
        Screen(String host, int port, String name, String id) { this.host = host; this.port = port; this.name = name; this.id = id; }
    }

    interface Listener { void onScreens(List<Screen> screens); }

    private final Context app;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Screen> found = new LinkedHashMap<>();
    private volatile boolean running;
    private DatagramSocket socket;
    private WifiManager.MulticastLock lock;

    Finder(Context c, Listener l) { app = c.getApplicationContext(); listener = l; }

    void start() {
        if (running) return;
        running = true;
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) { lock = wm.createMulticastLock("iGarage Connect"); lock.setReferenceCounted(false); lock.acquire(); }
        } catch (Exception ignored) { }
        Thread listen = new Thread(this::listen, "GarageLinkFinder");
        listen.setDaemon(true);
        listen.start();
        Thread ask = new Thread(this::ask, "GarageLinkProbe");
        ask.setDaemon(true);
        ask.start();
    }

    void stop() {
        running = false;
        try { if (socket != null) socket.close(); } catch (Exception ignored) { }
        try { if (lock != null) lock.release(); } catch (Exception ignored) { }
    }

    private void listen() {
        try {
            DatagramSocket s = new DatagramSocket(null);
            s.setReuseAddress(true);
            s.setBroadcast(true);
            s.bind(new java.net.InetSocketAddress(Wire.UDP_PORT));
            socket = s;
            byte[] buf = new byte[512];
            while (running) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                s.receive(p);
                String[] f = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).split("\n");
                if (f.length >= 6 && Wire.MAGIC.equals(f[0]) && "HERE".equals(f[2])) {
                    try {
                        Screen sc = new Screen(p.getAddress().getHostAddress(), Integer.parseInt(f[3].trim()), f[4], f[5]);
                        sc.seen = SystemClock.uptimeMillis();
                        synchronized (found) { found.put(sc.id, sc); }
                        publish();
                    } catch (NumberFormatException ignored) { }
                }
            }
        } catch (Exception e) {
            // el puerto lo puede tener otra app; igual quedan la dirección escrita a mano y la última pantalla
        }
    }

    private void ask() {
        byte[] probe = (Wire.MAGIC + "\n" + Wire.VERSION + "\nPROBE").getBytes(StandardCharsets.UTF_8);
        while (running) {
            DatagramSocket s = socket;
            if (s != null) {
                for (InetAddress a : broadcasts()) {
                    try { s.send(new DatagramPacket(probe, probe.length, a, Wire.UDP_PORT)); } catch (Exception ignored) { }
                }
            }
            // las pantallas que dejaron de avisar hace más de 8 s se quitan de la lista
            boolean changed = false;
            long now = SystemClock.uptimeMillis();
            synchronized (found) {
                for (java.util.Iterator<Screen> it = found.values().iterator(); it.hasNext(); ) {
                    if (now - it.next().seen > 8000) { it.remove(); changed = true; }
                }
            }
            if (changed) publish();
            SystemClock.sleep(1500);
        }
    }

    private void publish() {
        final List<Screen> list;
        synchronized (found) { list = new ArrayList<>(found.values()); }
        main.post(() -> { if (running) listener.onScreens(list); });
    }

    private static List<InetAddress> broadcasts() {
        List<InetAddress> out = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) if (ia.getBroadcast() != null) out.add(ia.getBroadcast());
            }
        } catch (Exception ignored) { }
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) { }
        return out;
    }
}
