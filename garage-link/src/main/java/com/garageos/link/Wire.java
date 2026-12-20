package com.garageos.link;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** Protocolo iGarage Connect del lado del celular (la descripción completa está en Link.java de iGARAGE). */
final class Wire {
    private Wire() { }

    static final int VERSION = 2;
    static final int UDP_PORT = 47331;
    static final int TCP_PORT = 47332;
    static final String MAGIC = "GRLK";
    static final String SIGN_PREFIX = "GARAGE-LINK2";

    static final int CHALLENGE = 0x01, AUTH = 0x02, WELCOME = 0x03, REJECT = 0x04, PAIR = 0x05;
    static final int CONFIG = 0x10, FRAME = 0x11, KEYFRAME = 0x12, VIEW = 0x13, DEC_FAIL = 0x14, FPS = 0x15;
    static final int CTRL = 0x16, TOUCH = 0x17, KEY = 0x18, ROTATE = 0x19, ORIENT = 0x1A;
    static final int PING = 0x20, PONG = 0x21, BYE = 0x30;

    static final int CAP_TOUCH = 1, CAP_ROTATE = 2;
    static final int ORIENT_CAN = 1, ORIENT_LAND = 2;
    static final int CTRL_OFF = 0, CTRL_ON = 1, CTRL_NO = 2;
    static final int T_DOWN = 0, T_MOVE = 1, T_UP = 2, T_CANCEL = 3;
    static final int K_BACK = 1, K_HOME = 2, K_RECENTS = 3;
    static final int R_SIGNATURE = 1, R_VERSION = 2, R_BUSY = 3, R_DENIED = 4;

    private static final int MAX_MESSAGE = 4 * 1024 * 1024;

    static final class Message {
        final int type;
        final byte[] data;
        Message(int type, byte[] data) { this.type = type; this.data = data; }
    }

    static Message read(DataInputStream in) throws IOException {
        int type = in.read();
        if (type < 0) throw new EOFException();
        int size = in.readInt();
        if (size < 0 || size > MAX_MESSAGE) throw new IOException("Mensaje inválido de " + size + " bytes");
        byte[] data = new byte[size];
        in.readFully(data);
        return new Message(type, data);
    }

    /** Encabezado y datos en una sola escritura, para que no se mezclen dos mensajes de hilos distintos. */
    static void write(OutputStream out, int type, byte[] data) throws IOException {
        int size = data == null ? 0 : data.length;
        byte[] packet = new byte[5 + size];
        packet[0] = (byte) type;
        packet[1] = (byte) (size >>> 24);
        packet[2] = (byte) (size >>> 16);
        packet[3] = (byte) (size >>> 8);
        packet[4] = (byte) size;
        if (size > 0) System.arraycopy(data, 0, packet, 5, size);
        synchronized (out) {
            out.write(packet);
            out.flush();
        }
    }

    static int u16(byte[] d, int at) { return ((d[at] & 255) << 8) | (d[at + 1] & 255); }

    static int u32(byte[] d, int at) { return (u16(d, at) << 16) | u16(d, at + 2); }

    static void putU16(ByteArrayOutputStream o, int v) { o.write(v >>> 8); o.write(v); }

    static void putU32(ByteArrayOutputStream o, int v) { putU16(o, v >>> 16); putU16(o, v); }

    static void putLong(ByteArrayOutputStream o, long v) { for (int i = 56; i >= 0; i -= 8) o.write((int) (v >>> i)); }

    static void putText(ByteArrayOutputStream o, String s) {
        byte[] b = (s == null ? "" : s).getBytes(StandardCharsets.UTF_8);
        int n = Math.min(b.length, 400);
        putU16(o, n);
        o.write(b, 0, n);
    }

    static void putBlock(ByteArrayOutputStream o, byte[] b) {
        putU16(o, b.length);
        o.write(b, 0, b.length);
    }

    static String text(byte[] d, int[] pos) {
        int n = u16(d, pos[0]);
        String s = new String(d, pos[0] + 2, n, StandardCharsets.UTF_8);
        pos[0] += 2 + n;
        return s;
    }

    /** Mismo cálculo que la pantalla: los dos muestran este código al vincular. */
    static String pairCode(byte[] nonce, byte[] publicKey) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(nonce);
            d.update(publicKey);
            byte[] h = d.digest();
            long v = ((h[0] & 0x7FL) << 24) | ((h[1] & 255L) << 16) | ((h[2] & 255L) << 8) | (h[3] & 255L);
            String c = String.format(Locale.US, "%06d", v % 1000000L);
            return c.substring(0, 3) + " " + c.substring(3);
        } catch (Exception e) {
            return "--- ---";
        }
    }
}
