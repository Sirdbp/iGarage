package com.garageos.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Protocolo de iGarage Connect («Pantalla del celular»). Todo va por la red local, sin internet ni servidores.
 *
 * Descubrimiento (UDP 47331, texto UTF-8 con campos separados por «\n»):
 *   celular → difusión: «GRLK\n2\nPROBE»
 *   pantalla → respuesta directa y aviso cada 2 s por difusión: «GRLK\n2\nHERE\n<puerto TCP>\n<nombre>\n<id>»
 *
 * Sesión (TCP 47332, la pantalla es el servidor). Cada mensaje: tipo (1 byte), largo (4 bytes, big endian), datos.
 *   CHALLENGE pantalla→celular: versión (1), número al azar (32), ancho y alto de la pantalla (2+2), nombre (UTF),
 *             capacidades de la pantalla (4)
 *   AUTH      celular→pantalla: versión (1), versión de la app (UTF), nombre del celular (UTF), llave pública del
 *             celular (2 + X.509 EC P-256), firma (2 + bytes), capacidades del celular (4).
 *             La firma es SHA256withECDSA sobre «GARAGE-LINK2» + número al azar + nombre del celular (UTF-8), con la
 *             llave propia de ese celular (Android Keystore; nunca sale del celular).
 *   PAIR      pantalla→celular: es un celular nuevo. Los dos muestran el mismo código de 6 cifras (pairCode) y en la
 *             pantalla se toca «Permitir». Desde ahí la pantalla recuerda la llave de ese celular.
 *   WELCOME / REJECT (motivo, 1)  pantalla→celular
 *   CONFIG    celular→pantalla: ancho y alto del video (2+2) + SPS/PPS de H.264 (Annex B)
 *   FRAME     celular→pantalla: banderas (1; 1 = cuadro clave), tiempo en µs (8), cuadro H.264 (Annex B)
 *   KEYFRAME  pantalla→celular: pide un cuadro clave (al abrir el panel o tras perder cuadros)
 *   VIEW      pantalla→celular: 1 = el panel está a la vista, 0 = escondido (el celular deja de mandar video)
 *   DEC_FAIL  pantalla→celular: ancho y alto (2+2) que el decodificador no aceptó; el celular baja la resolución
 *   FPS       pantalla→celular: cuadros por segundo (1) que la pantalla alcanza a mostrar (30 al conectar)
 *   CTRL      celular→pantalla: estado del control táctil (1): CTRL_OFF = falta activar la accesibilidad de
 *             iGarage Connect, CTRL_ON = listo, CTRL_NO = el celular no puede. Al conectar y cada vez que cambia.
 *   TOUCH     pantalla→celular: acción (1: T_DOWN, T_MOVE, T_UP, T_CANCEL), x e y (2+2, de 0 a 65535 dentro del
 *             cuadro de video), ancho y alto del video que se tocó (2+2; si el celular ya giró, el toque se descarta)
 *   KEY       pantalla→celular: botón del sistema (1: K_BACK, K_HOME, K_RECENTS)
 *   ROTATE    pantalla→celular: 1 = poner el celular en horizontal, 0 = dejarlo como el usuario lo tenga
 *   ORIENT    celular→pantalla: bandera (1): ORIENT_CAN = puede girar (permiso «Mostrar sobre otras apps»),
 *             ORIENT_LAND = está forzado a horizontal. Al conectar y cada vez que cambia.
 *   PING/PONG en los dos sentidos: 8 bytes que se devuelven tal cual (para medir la demora)
 *   BYE       cualquiera de los dos: se termina la sesión
 */
final class Link {
    private Link() { }

    static final int VERSION = 2;
    static final int UDP_PORT = 47331;
    static final int TCP_PORT = 47332;
    static final String MAGIC = "GRLK";
    static final String SIGN_PREFIX = "GARAGE-LINK2";

    static final int CHALLENGE = 0x01, AUTH = 0x02, WELCOME = 0x03, REJECT = 0x04, PAIR = 0x05;
    static final int CONFIG = 0x10, FRAME = 0x11, KEYFRAME = 0x12, VIEW = 0x13, DEC_FAIL = 0x14, FPS = 0x15;
    static final int CTRL = 0x16, TOUCH = 0x17, KEY = 0x18, ROTATE = 0x19, ORIENT = 0x1A;
    static final int PING = 0x20, PONG = 0x21, BYE = 0x30;

    /** Capacidades que se anuncian en el saludo (CHALLENGE / AUTH). */    static final int CAP_TOUCH = 1, CAP_ROTATE = 2;
    static final int ORIENT_CAN = 1, ORIENT_LAND = 2;
    static final int CTRL_OFF = 0, CTRL_ON = 1, CTRL_NO = 2;
    static final int T_DOWN = 0, T_MOVE = 1, T_UP = 2, T_CANCEL = 3;
    static final int K_BACK = 1, K_HOME = 2, K_RECENTS = 3;

    static final int R_SIGNATURE = 1, R_VERSION = 2, R_BUSY = 3, R_DENIED = 4;
    static final int MAX_MSG = 4 * 1024 * 1024;

    static final class Msg {
        final int type;
        final byte[] data;
        Msg(int type, byte[] data) { this.type = type; this.data = data; }
    }

    static Msg read(DataInputStream in) throws IOException {
        int t = in.read();
        if (t < 0) throw new EOFException();
        int n = in.readInt();
        if (n < 0 || n > MAX_MSG) throw new IOException("mensaje de " + n + " bytes");
        byte[] d = new byte[n];
        in.readFully(d);
        return new Msg(t, d);
    }

    /** Escribe un mensaje entero de una vez (el encabezado y los datos en el mismo paquete). */
    static void write(OutputStream out, int type, byte[] data) throws IOException {
        int n = data == null ? 0 : data.length;
        byte[] b = new byte[5 + n];
        b[0] = (byte) type;
        b[1] = (byte) (n >>> 24); b[2] = (byte) (n >>> 16); b[3] = (byte) (n >>> 8); b[4] = (byte) n;
        if (n > 0) System.arraycopy(data, 0, b, 5, n);
        synchronized (out) { out.write(b); out.flush(); }
    }

    static byte[] u16pair(int a, int b) {
        return new byte[]{(byte) (a >>> 8), (byte) a, (byte) (b >>> 8), (byte) b};
    }

    static int u16(byte[] d, int at) { return ((d[at] & 255) << 8) | (d[at + 1] & 255); }

    static int u32(byte[] d, int at) { return (u16(d, at) << 16) | u16(d, at + 2); }

    static byte[] u32(int v) { return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v}; }

    static long u64(byte[] d, int at) {
        long v = 0;
        for (int i = 0; i < 8; i++) v = (v << 8) | (d[at + i] & 255);
        return v;
    }

    static void utf(ByteArrayOutputStream o, String s) {
        byte[] b;
        try { b = (s == null ? "" : s).getBytes("UTF-8"); } catch (Exception e) { b = new byte[0]; }
        int n = Math.min(b.length, 400);
        o.write(n >>> 8); o.write(n);
        o.write(b, 0, n);
    }

    /** Lee un texto UTF (2 bytes de largo + bytes) desde pos[0] y avanza pos[0]. */
    static String utf(byte[] d, int[] pos) {
        int n = u16(d, pos[0]);
        pos[0] += 2;
        String s;
        try { s = new String(d, pos[0], n, "UTF-8"); } catch (Exception e) { s = ""; }
        pos[0] += n;
        return s;
    }

    /** ¿La firma es de la llave que el celular dice tener? (prueba que tiene la llave privada) */
    static boolean verify(byte[] nonce, String device, byte[] pub, byte[] sig) {
        try {
            ByteArrayOutputStream m = new ByteArrayOutputStream();
            m.write(SIGN_PREFIX.getBytes("UTF-8"));
            m.write(nonce);
            m.write(device.getBytes("UTF-8"));
            PublicKey k = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(pub));
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(k);
            s.update(m.toByteArray());
            return s.verify(sig);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Huella de la llave de un celular (para recordarlo): SHA-256 en hexadecimal. */
    static String fingerprint(byte[] pub) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(pub);
            StringBuilder b = new StringBuilder();
            for (byte x : h) b.append(String.format(java.util.Locale.US, "%02x", x & 255));
            return b.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** Código de 6 cifras que muestran los dos lados al vincular: SHA-256(número al azar + llave del celular). */
    static String pairCode(byte[] nonce, byte[] pub) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(nonce);
            d.update(pub);
            byte[] h = d.digest();
            long v = ((h[0] & 0x7FL) << 24) | ((h[1] & 255L) << 16) | ((h[2] & 255L) << 8) | (h[3] & 255L);
            return String.format(java.util.Locale.US, "%06d", v % 1000000L);
        } catch (Throwable t) {
            return "000000";
        }
    }
    /** Separa SPS y PPS (cada uno con su código de inicio) para csd-0 y csd-1 del decodificador. */
    static byte[][] splitCsd(byte[] d) {
        List<Integer> starts = new ArrayList<Integer>();
        for (int i = 0; i + 3 < d.length; i++) {
            if (d[i] == 0 && d[i + 1] == 0 && (d[i + 2] == 1 || (d[i + 2] == 0 && d[i + 3] == 1))) {
                starts.add(i);
                i += d[i + 2] == 1 ? 2 : 3;
            }
        }
        byte[] sps = null, pps = null;
        for (int j = 0; j < starts.size(); j++) {
            int a = starts.get(j), b = j + 1 < starts.size() ? starts.get(j + 1) : d.length;
            int hdr = d[a + 2] == 1 ? 3 : 4;
            if (a + hdr >= d.length) continue;
            int type = d[a + hdr] & 0x1F;
            byte[] nal = new byte[b - a];
            System.arraycopy(d, a, nal, 0, nal.length);
            if (type == 7 && sps == null) sps = nal;
            else if (type == 8 && pps == null) pps = nal;
        }
        return new byte[][]{sps, pps};
    }

    /** Direcciones IPv4 de esta pantalla en la red local (para conectar a mano desde el celular). */
    static List<String> localIps() {
        List<String> out = new ArrayList<String>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> ad = ni.getInetAddresses();
                while (ad.hasMoreElements()) {
                    InetAddress a = ad.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) out.add(a.getHostAddress());
                }
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
        return out;
    }

    /** Direcciones de difusión de las redes locales (además de 255.255.255.255). */
    static List<InetAddress> broadcasts() {
        List<InetAddress> out = new ArrayList<InetAddress>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null) out.add(ia.getBroadcast());
                }
            }
        } catch (Throwable ignored) { Guard.soft(ignored); }
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Throwable ignored) { Guard.soft(ignored); }
        return out;
    }
}
