package com.garageos.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.security.SecureRandom;
import java.util.Map;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Cliente WebSocket mínimo (RFC 6455) para el asistente de voz, sin librerías: ws:// y wss://, texto y binario,
 * ping/pong y cierre. Un hilo lee; enviar es seguro desde cualquier hilo.
 */
final class Ws {
    interface Listener {
        void onOpen();
        void onText(String s);
        void onBinary(byte[] b);
        void onClose(String why);
    }

    private final Listener l;
    private Socket sock;
    private InputStream in;
    private OutputStream out;
    private volatile boolean closed;
    private final SecureRandom rnd = new SecureRandom();

    Ws(Listener l) { this.l = l; }

    /** Conecta en un hilo nuevo; avisa con onOpen o onClose. */
    void connect(final String url, final Map<String, String> headers) {
        new Thread(new Runnable() { public void run() {
            try {
                open(url, headers);
            } catch (Throwable e) {
                fail("no conecta: " + e.getMessage());
                return;
            }
            l.onOpen();
            loop();
        }}, "voz-ws").start();
    }

    private void open(String url, Map<String, String> headers) throws Exception {
        URI u = new URI(url);
        boolean tls = "wss".equalsIgnoreCase(u.getScheme()) || "https".equalsIgnoreCase(u.getScheme());
        String host = u.getHost();
        int port = u.getPort() > 0 ? u.getPort() : tls ? 443 : 80;
        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), 10000);
        s.setTcpNoDelay(true);
        if (tls) {
            SSLSocket ss = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, host, port, true);
            ss.startHandshake();
            if (!javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ss.getSession())) {
                ss.close();
                throw new IOException("el certificado no es de " + host);
            }
            s = ss;
        }
        s.setSoTimeout(15000);
        sock = s;
        in = new BufferedInputStream(s.getInputStream(), 16384);
        out = s.getOutputStream();
        byte[] k = new byte[16];
        rnd.nextBytes(k);
        String path = (u.getRawPath() == null || u.getRawPath().isEmpty() ? "/" : u.getRawPath())
            + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
        StringBuilder req = new StringBuilder();
        req.append("GET ").append(path).append(" HTTP/1.1\r\n")
            .append("Host: ").append(host).append(port == 443 || port == 80 ? "" : ":" + port).append("\r\n")
            .append("Upgrade: websocket\r\nConnection: Upgrade\r\n")
            .append("Sec-WebSocket-Key: ").append(android.util.Base64.encodeToString(k, android.util.Base64.NO_WRAP)).append("\r\n")
            .append("Sec-WebSocket-Version: 13\r\n")
            .append("User-Agent: garage-os/1\r\n");
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet())
            req.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        req.append("\r\n");
        out.write(req.toString().getBytes("UTF-8"));
        out.flush();
        String status = line();
        if (status == null || !status.contains(" 101")) throw new IOException("respuesta " + status);
        while (true) {
            String h = line();
            if (h == null) throw new IOException("cabeceras cortadas");
            if (h.isEmpty()) break;
        }
        s.setSoTimeout(60000);   // si la Wi-Fi se cae sin cerrar la conexión, no quedarse colgado para siempre
        new Thread(new Runnable() { public void run() {   // ping cada 20 s para mantener viva la conexión
            while (!closed) {
                try { Thread.sleep(20000); } catch (InterruptedException e) { return; }
                if (!closed) send(9, new byte[0]);
            }
        }}, "voz-ping").start();
    }

    private String line() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
        }
        if (c < 0 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private void loop() {
        ByteArrayOutputStream frag = new ByteArrayOutputStream();
        int fragOp = 0;
        try {
            while (!closed) {
                int b0 = in.read(), b1 = in.read();
                if (b0 < 0 || b1 < 0) break;
                boolean fin = (b0 & 0x80) != 0;
                int op = b0 & 0x0F;
                long len = b1 & 0x7F;
                if (len == 126) { byte[] x = new byte[2]; full(x); len = ((x[0] & 0xFF) << 8) | (x[1] & 0xFF); }
                else if (len == 127) { byte[] x = new byte[8]; full(x); len = 0; for (int i = 0; i < 8; i++) len = (len << 8) | (x[i] & 0xFF); }
                byte[] mask = null;
                if ((b1 & 0x80) != 0) { mask = new byte[4]; full(mask); }
                if (len > 8 * 1024 * 1024) throw new IOException("trama enorme");
                byte[] p = new byte[(int) len];
                full(p);
                if (mask != null) for (int i = 0; i < p.length; i++) p[i] ^= mask[i & 3];
                if (op == 8) { send(8, new byte[0]); break; }
                if (op == 9) { send(10, p); continue; }
                if (op == 10) continue;
                if (op == 0) { frag.write(p); if (!fin) continue; p = frag.toByteArray(); op = fragOp; frag.reset(); }
                else if (!fin) { fragOp = op; frag.reset(); frag.write(p); continue; }
                if (op == 1) l.onText(new String(p, "UTF-8"));
                else if (op == 2) l.onBinary(p);
            }
            fail("cerrado por el servidor");
        } catch (Throwable e) {
            fail(closed ? "cerrado" : "conexión perdida: " + e.getMessage());
        }
    }

    private void full(byte[] b) throws IOException {
        int o = 0;
        while (o < b.length) {
            int n = in.read(b, o, b.length - o);
            if (n < 0) throw new IOException("fin de datos");
            o += n;
        }
    }

    /**
     * Todo lo que se envía pasa por un solo hilo propio, en orden: Android no deja escribir en la red desde el hilo
     * de la pantalla (NetworkOnMainThreadException), y así «listen start/stop» nunca se pierde.
     */
    private final java.util.concurrent.ExecutorService tx = java.util.concurrent.Executors.newSingleThreadExecutor();

    private boolean post(final int op, final byte[] p) {
        if (closed && op != 8) return false;
        try {
            tx.execute(new Runnable() { public void run() { send(op, p); } });
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    boolean text(String s) {
        try { return post(1, s.getBytes("UTF-8")); } catch (Throwable e) { return false; }
    }

    boolean binary(byte[] b) { return post(2, b); }

    private synchronized boolean send(int op, byte[] p) {
        if (out == null || (closed && op != 8)) return false;
        try {
            int n = p.length;
            byte[] hdr = new byte[14];
            int h = 0;
            hdr[h++] = (byte) (0x80 | op);
            if (n < 126) hdr[h++] = (byte) (0x80 | n);
            else if (n < 65536) { hdr[h++] = (byte) (0x80 | 126); hdr[h++] = (byte) (n >> 8); hdr[h++] = (byte) n; }
            else { hdr[h++] = (byte) (0x80 | 127); for (int i = 7; i >= 0; i--) hdr[h++] = (byte) (i >= 4 ? 0 : n >> (8 * i)); }
            byte[] m = new byte[4];
            rnd.nextBytes(m);
            System.arraycopy(m, 0, hdr, h, 4);
            h += 4;
            byte[] fr = new byte[h + n];   // cabecera y datos en una sola escritura (un solo registro TLS)
            System.arraycopy(hdr, 0, fr, 0, h);
            for (int i = 0; i < n; i++) fr[h + i] = (byte) (p[i] ^ m[i & 3]);
            out.write(fr);
            out.flush();
            return true;
        } catch (Throwable e) {
            Voz.log("ws ↑ error op=" + op + ": " + e);
            return false;
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        try {
            tx.execute(new Runnable() { public void run() {
                send(8, new byte[]{0x03, (byte) 0xE8});
                try { if (sock != null) sock.close(); } catch (Throwable ignored) { Guard.soft(ignored); }
            }});
            tx.shutdown();
        } catch (Throwable e) {
            try { if (sock != null) sock.close(); } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }

    private boolean reported;
    private void fail(String why) {
        synchronized (this) { if (reported) return; reported = true; }
        closed = true;
        try { if (sock != null) sock.close(); } catch (Throwable ignored) { Guard.soft(ignored); }
        try { tx.shutdown(); } catch (Throwable ignored) { Guard.soft(ignored); }
        l.onClose(why);
    }
}
