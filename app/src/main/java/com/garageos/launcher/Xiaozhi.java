package com.garageos.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Conexión con Xiaozhi (servidor público xiaozhi.me o uno propio), según el protocolo del firmware
 * 78/xiaozhi-esp32: consulta OTA (activación con código de 6 dígitos y datos del WebSocket), y luego una sesión
 * WebSocket con mensajes JSON (hello, listen, stt, tts, mcp…) y audio Opus en tramas binarias.
 */
final class Xiaozhi {
    static final String OTA_DEFAULT = "https://api.tenclass.net/xiaozhi/ota/";
    static final String WS_DEFAULT = "wss://api.tenclass.net/xiaozhi/v1/";

    interface Events {
        void onReady();
        void onStt(String text);
        void onTts(String state, String text);
        void onEmotion(String emotion);
        void onMcp(JSONObject payload);
        void onAudio(byte[] opus);
        void onClosed(String why);
    }

    /** Respuesta de la consulta OTA. */
    static final class Ota {
        String code, message, challenge, wsUrl, token;
        int timeoutMs;
        boolean needsActivation() { return code != null || challenge != null; }
    }

    final SharedPreferences sp;
    final String deviceId, clientId;
    private Ws ws;
    private Events ev;
    volatile String sessionId = "";
    volatile int serverRate = 24000;
    private volatile boolean ready;

    Xiaozhi(Context c) {
        sp = c.getSharedPreferences("voz", Context.MODE_PRIVATE);
        String d = sp.getString("device_id", null), u = sp.getString("client_id", null);
        if (d == null) {   // una «MAC» propia, inventada una sola vez (bit de dirección local encendido)
            byte[] m = new byte[6];
            new SecureRandom().nextBytes(m);
            m[0] = (byte) ((m[0] & 0xFC) | 0x02);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 6; i++) b.append(i > 0 ? ":" : "").append(String.format("%02x", m[i] & 0xFF));
            d = b.toString();
        }
        if (u == null) u = UUID.randomUUID().toString();
        sp.edit().putString("device_id", d).putString("client_id", u).apply();
        deviceId = d;
        clientId = u;
    }

    String otaUrl() {
        String u = sp.getString("ota_url", "").trim();
        return u.isEmpty() ? OTA_DEFAULT : u;
    }

    // ───────────── OTA y activación (llamar desde un hilo de fondo) ─────────────

    Ota checkOta() throws Exception {
        JSONObject app = new JSONObject().put("name", "xiaozhi").put("version", "2.0.0")
            .put("compile_time", "2026-12-08T00:00:00Z").put("idf_version", "android")
            .put("elf_sha256", sha256Hex(clientId));
        JSONObject board = new JSONObject().put("type", "garage-os").put("name", "garage-os")
            .put("mac", deviceId).put("carrier", "android");
        JSONObject body = new JSONObject().put("version", 2).put("language", "es-ES")
            .put("flash_size", 16777216).put("minimum_free_heap_size", 8318916)
            .put("mac_address", deviceId).put("uuid", clientId).put("chip_model_name", "android")
            .put("application", app).put("board", board);
        String resp = http("POST", otaUrl(), body.toString(), null);
        String safe = resp.replaceAll("\"(token|password)\"\\s*:\\s*\"[^\"]*\"", "\"$1\":\"…\"");
        Voz.log("OTA ← " + safe.substring(0, Math.min(600, safe.length())));
        JSONObject r = new JSONObject(resp);
        Ota o = new Ota();
        JSONObject a = r.optJSONObject("activation");
        if (a != null) {
            o.code = a.optString("code", null);
            o.message = a.optString("message", null);
            o.challenge = a.optString("challenge", null);
            o.timeoutMs = a.optInt("timeout_ms", 0);
        }
        JSONObject w = r.optJSONObject("websocket");
        if (w != null) {
            o.wsUrl = w.optString("url", null);
            o.token = w.optString("token", null);
            if (o.wsUrl != null && !o.wsUrl.isEmpty()) {
                sp.edit().putString("ws_url", o.wsUrl).putString("ws_token", o.token == null ? "" : o.token).apply();
            }
        }
        if (!o.needsActivation() && (o.wsUrl != null)) sp.edit().putBoolean("activated", true).apply();
        return o;
    }

    /** 200 = listo, 202 = aún esperando que escribas el código en la consola, otro = error. */
    int activate() {
        try {
            String u = otaUrl();
            u += u.endsWith("/") ? "activate" : "/activate";
            int[] code = new int[1];
            http("POST", u, "{}", code);
            return code[0];
        } catch (Throwable e) {
            return -1;
        }
    }

    boolean activated() { return sp.getBoolean("activated", false) && !sp.getString("ws_url", "").isEmpty(); }

    void forget() {
        sp.edit().remove("activated").remove("ws_url").remove("ws_token").apply();
    }

    private String http(String method, String url, String body, int[] codeOut) throws Exception {
        HttpURLConnection c = Net.open(url, 12000);
        c.setRequestMethod(method);
        c.setRequestProperty("Activation-Version", "1");
        c.setRequestProperty("Device-Id", deviceId);
        c.setRequestProperty("Client-Id", clientId);
        c.setRequestProperty("User-Agent", "garage-os/1");
        c.setRequestProperty("Accept-Language", "es-ES");
        c.setRequestProperty("Content-Type", "application/json");
        if (body != null) {
            c.setDoOutput(true);
            OutputStream o = c.getOutputStream();
            o.write(body.getBytes("UTF-8"));
            o.close();
        }
        int code = c.getResponseCode();
        if (codeOut != null) codeOut[0] = code;
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            in.close();
        }
        c.disconnect();
        String s = b.toString("UTF-8");
        if (codeOut == null && code != 200) throw new Exception("HTTP " + code + " " + s);
        return s;
    }

    private static String sha256Hex(String s) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x & 0xFF));
            return b.toString();
        } catch (Throwable e) {
            return "";
        }
    }

    // ───────────── sesión WebSocket ─────────────

    boolean isOpen() { return ready; }

    void open(Events e) {
        close();
        ev = e;
        ready = false;
        sessionId = "";
        String url = sp.getString("ws_url", "");
        if (url.isEmpty()) url = WS_DEFAULT;
        String token = sp.getString("ws_token", "");
        Voz.log("conectando a " + url + " (token de " + token.length() + " caracteres)");
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Authorization", "Bearer " + (token.isEmpty() ? "test-token" : token));
        h.put("Protocol-Version", "1");
        h.put("Device-Id", deviceId);
        h.put("Client-Id", clientId);
        final Ws[] me = new Ws[1];
        final Ws w = new Ws(new Ws.Listener() {
            public void onOpen() {
                if (ws != me[0]) return;
                try {
                    JSONObject hello = new JSONObject().put("type", "hello").put("version", 1)
                        .put("features", new JSONObject().put("mcp", true)).put("transport", "websocket")
                        .put("audio_params", new JSONObject().put("format", "opus").put("sample_rate", VozAudio.MIC_RATE)
                            .put("channels", 1).put("frame_duration", 20));
                    send(hello);
                } catch (Throwable ignored) { Guard.soft(ignored); }
            }
            public void onText(String s) { if (ws == me[0]) handle(s); }
            public void onBinary(byte[] b) {
                if ((++recv % 250) == 1) Voz.log("audio recibido del servidor: " + recv + " paquetes");
                Events x = ev; if (x != null && ws == me[0]) x.onAudio(b);
            }
            public void onClose(String why) {
                if (ws != me[0]) return;
                ready = false;
                Events x = ev;
                if (x != null) x.onClosed(why);
            }
        });
        me[0] = w;
        ws = w;
        w.connect(url, h);
    }

    private void handle(String s) {
        Events x = ev;
        if (x == null) return;
        try {
            JSONObject j = new JSONObject(s);
            String t = j.optString("type");
            Voz.log("servidor → " + (s.length() > 300 ? s.substring(0, 300) : s));
            if ("hello".equals(t)) {
                sessionId = j.optString("session_id", "");
                JSONObject ap = j.optJSONObject("audio_params");
                if (ap != null) serverRate = ap.optInt("sample_rate", 24000);
                ready = true;
                x.onReady();
            } else if ("stt".equals(t)) {
                x.onStt(j.optString("text"));
            } else if ("tts".equals(t)) {
                x.onTts(j.optString("state"), j.optString("text", null));
            } else if ("llm".equals(t)) {
                x.onEmotion(j.optString("emotion"));
            } else if ("mcp".equals(t)) {
                JSONObject p = j.optJSONObject("payload");
                if (p != null) x.onMcp(p);
            } else if ("alert".equals(t)) {
                x.onTts("alert", j.optString("message"));
            }
        } catch (Throwable e) {
            Voz.log("mensaje raro: " + s);
        }
    }

    void listen(boolean start) {
        try {
            JSONObject j = new JSONObject().put("session_id", sessionId).put("type", "listen")
                .put("state", start ? "start" : "stop");
            if (start) j.put("mode", "manual");
            send(j);
        } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    void abort() {
        try { send(new JSONObject().put("session_id", sessionId).put("type", "abort")); } catch (Throwable ignored) { Guard.soft(ignored); }
    }

    void mcpReply(JSONObject payload) {
        try { send(new JSONObject().put("session_id", sessionId).put("type", "mcp").put("payload", payload)); }
        catch (Throwable ignored) { Guard.soft(ignored); }
    }

    private int sent, recv;
    void audio(byte[] opus) {
        Ws w = ws;
        if (w != null && ready && w.binary(opus)) {
            if ((++sent % 250) == 0) Voz.log("audio enviado: " + sent + " paquetes, último " + opus.length + " bytes");
        }
    }

    private void send(JSONObject j) { Ws w = ws; if (w != null) { Voz.log("→ servidor " + j); w.text(j.toString()); } }

    void close() {
        Ws w = ws;
        ws = null;
        ev = null;
        ready = false;
        if (w != null) w.close();
    }
}
