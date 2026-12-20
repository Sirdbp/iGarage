package com.garageos.link;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;

/**
 * La transmisión: se conecta a la pantalla del carro, se presenta con la llave del celular (o se vincula con el código),
 * comprime la pantalla en H.264 y atiende lo que pide el carro (cuadro clave, ritmo, tamaño, toques, botones, giro).
 */
public final class CastService extends Service {

    static final String EXTRA_HOST = "host", EXTRA_PORT = "port", EXTRA_NAME = "name";
    static final String EXTRA_RESULT = "result", EXTRA_DATA = "data";
    private static final String ACTION_STOP = "com.garageos.link.STOP";
    private static final String CHANNEL = "cast";
    private static final String TAG = "GarageLink";

    static final int IDLE = 0, CONNECTING = 1, PAIRING = 2, LIVE = 3;

    interface Listener { void onCastState(); }

    // estado para la pantalla de la app (se lee en el hilo principal)
    static volatile int state = IDLE;
    static volatile String status = "";
    static volatile String pairCode = "";
    static volatile String screenName = "";
    static volatile int rttMs = -1;
    static volatile boolean carVisible;
    private static Listener listener;
    private static volatile CastService instance;

    static void setListener(Listener l) { listener = l; }

    static CastService get() { return instance; }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object codecLock = new Object();
    private volatile boolean running;
    private Socket socket;
    private volatile OutputStream out;
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaCodec encoder;
    private Surface input;
    private Thread drain;
    private Overlay overlay;
    private DisplayManager.DisplayListener rotationWatch;
    private int lastRotation = -1;

    // lo que pide el carro
    private volatile boolean visible = true;
    private volatile int fps = 30;
    private volatile int maxSide;
    private volatile boolean wantLandscape;
    private int videoW, videoH;
    private int sentCtrl = -1, sentOrient = -1;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        final String host = intent.getStringExtra(EXTRA_HOST);
        final int port = intent.getIntExtra(EXTRA_PORT, Wire.TCP_PORT);
        screenName = intent.getStringExtra(EXTRA_NAME) == null ? host : intent.getStringExtra(EXTRA_NAME);
        int result = intent.getIntExtra(EXTRA_RESULT, 0);
        Intent data = intent.getParcelableExtra(EXTRA_DATA);
        if (host == null || data == null) { stopSelf(); return START_NOT_STICKY; }

        Notification n = notification(getString(R.string.app_name), "Conectando con " + screenName + "…");
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, n);

        MediaProjectionManager pm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = pm.getMediaProjection(result, data);
        if (projection == null) { publish(IDLE, "Android no dio permiso para compartir la pantalla"); stopSelf(); return START_NOT_STICKY; }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                if (running) {
                    publish(IDLE, "Android detuvo la transmisión (¿se bloqueó el celular?). Toca «Transmitir» para seguir.");
                    stopSelf();
                }
            }
        }, main);

        instance = this;
        running = true;
        overlay = new Overlay(this);
        maxSide = Quality.maxSide(this);
        fps = 30;
        visible = true;
        TouchService.setOnChange(() -> sendControlState());
        watchRotation();
        Thread t = new Thread(() -> session(host, port), "GarageLinkSession");
        t.start();
        return START_NOT_STICKY;
    }

    // ───────────── sesión ─────────────

    private void session(String host, int port) {
        try {
            publish(CONNECTING, "Conectando con " + screenName + "…");
            Socket s = new Socket();
            socket = s;
            s.setTcpNoDelay(true);
            try { s.setSendBufferSize(512 * 1024); } catch (Exception ignored) { }
            s.connect(new InetSocketAddress(host, port), 6000);
            s.setSoTimeout(15000);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 64 * 1024));
            out = s.getOutputStream();

            // 1) el reto de la pantalla
            Wire.Message ch = Wire.read(in);
            if (ch.type == Wire.REJECT) throw new Refused(ch.data.length > 0 ? ch.data[0] : 0);
            if (ch.type != Wire.CHALLENGE) throw new IOException("La pantalla no respondió como iGARAGE");
            if ((ch.data[0] & 255) != Wire.VERSION) throw new Refused(Wire.R_VERSION);
            byte[] nonce = new byte[32];
            System.arraycopy(ch.data, 1, nonce, 0, 32);
            int[] pos = {37};
            String carName = Wire.text(ch.data, pos);
            if (carName.length() > 0) screenName = carName;

            // 2) la llave de este celular y su firma
            String device = deviceName();
            byte[] pub = DeviceKey.publicKey();
            ByteArrayOutputStream a = new ByteArrayOutputStream();
            a.write(Wire.VERSION);
            Wire.putText(a, BuildConfig.VERSION_NAME);
            Wire.putText(a, device);
            Wire.putBlock(a, pub);
            Wire.putBlock(a, DeviceKey.sign(nonce, device));
            Wire.putU32(a, Wire.CAP_TOUCH | Wire.CAP_ROTATE);
            Wire.write(out, Wire.AUTH, a.toByteArray());

            // 3) bienvenida, o vincular la primera vez
            Wire.Message r = Wire.read(in);
            if (r.type == Wire.PAIR) {
                pairCode = Wire.pairCode(nonce, pub);
                publish(PAIRING, "Toca «Permitir» en la pantalla del carro si muestra el mismo código");
                notify("Vincular con " + screenName, "Código " + pairCode);
                s.setSoTimeout(75000);
                r = Wire.read(in);
                pairCode = "";
            }
            if (r.type == Wire.REJECT) throw new Refused(r.data.length > 0 ? r.data[0] : 0);
            if (r.type != Wire.WELCOME) throw new IOException("La pantalla no aceptó la conexión");
            s.setSoTimeout(12000);
            remember(host, port, screenName);
            publish(LIVE, "Transmitiendo a " + screenName);
            notify("Transmitiendo a " + screenName, "Toca «Detener» para terminar");

            sendControlState();
            sendOrient();
            startVideo();
            startPings();

            // 4) lo que pide el carro
            while (running) {
                Wire.Message m = Wire.read(in);
                handle(m);
            }
        } catch (Refused e) {
            if (running) publish(IDLE, e.getMessage());
        } catch (Exception e) {
            Log.w(TAG, "Fin de la sesión: " + e);
            if (running) publish(IDLE, state == LIVE ? "Se perdió la conexión con la pantalla"
                    : "No se pudo conectar con la pantalla. Revisa que estén en la misma red.");
        } finally {
            if (running) main.post(this::stopSelf);
        }
    }

    private void handle(Wire.Message m) throws IOException {
        switch (m.type) {
            case Wire.KEYFRAME: requestKeyframe(); break;
            case Wire.VIEW:
                boolean v = m.data.length > 0 && m.data[0] != 0;
                carVisible = v;
                if (v && !visible) { visible = true; requestKeyframe(); } else visible = v;
                changed();
                break;
            case Wire.DEC_FAIL: {
                int w = Wire.u16(m.data, 0), h = Wire.u16(m.data, 2);
                int side = Math.max(w, h);
                int next = side > 960 ? 960 : side > 720 ? 720 : side > 540 ? 540 : 480;
                if (next < maxSide || side <= maxSide) { maxSide = Math.min(maxSide, next); restartVideo(); }
                break;
            }
            case Wire.FPS: {
                int f = m.data.length > 0 ? Math.max(5, Math.min(60, m.data[0] & 255)) : 30;
                if (f != fps) { fps = f; restartVideo(); }
                break;
            }
            case Wire.TOUCH: {
                TouchService ts = TouchService.get();
                if (ts == null || m.data.length < 9) break;
                int action = m.data[0] & 255;
                float x = Wire.u16(m.data, 1) / 65535f, y = Wire.u16(m.data, 3) / 65535f;
                int vw = Wire.u16(m.data, 5), vh = Wire.u16(m.data, 7);
                if ((vw > vh) != (videoW > videoH)) break;   // el celular ya giró: ese toque era del video anterior
                ts.touch(action, x, y);
                break;
            }
            case Wire.KEY: {
                TouchService ts = TouchService.get();
                if (ts != null && m.data.length > 0) ts.key(m.data[0] & 255);
                break;
            }
            case Wire.ROTATE:
                wantLandscape = m.data.length > 0 && m.data[0] != 0;
                overlay.set(wantLandscape, Quality.keepOn(this));
                main.postDelayed(this::sendOrient, 400);
                break;
            case Wire.PING: Wire.write(out, Wire.PONG, m.data); break;
            case Wire.PONG:
                if (m.data.length == 8) {
                    long t = 0;
                    for (int i = 0; i < 8; i++) t = (t << 8) | (m.data[i] & 255);
                    rttMs = (int) Math.max(0, SystemClock.uptimeMillis() - t);
                    changed();
                }
                break;
            case Wire.BYE: throw new java.io.EOFException();
            default: break;
        }
    }

    private void startPings() {
        Thread t = new Thread(() -> {
            while (running) {
                long now = SystemClock.uptimeMillis();
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                Wire.putLong(b, now);
                try { Wire.write(out, Wire.PING, b.toByteArray()); } catch (Exception e) { return; }
                SystemClock.sleep(2000);
            }
        }, "GarageLinkPing");
        t.setDaemon(true);
        t.start();
    }

    void sendControlState() {
        int c = Build.VERSION.SDK_INT < 24 ? Wire.CTRL_NO : TouchService.active() ? Wire.CTRL_ON : Wire.CTRL_OFF;
        if (c == sentCtrl || out == null || state != LIVE) return;
        sentCtrl = c;
        send(Wire.CTRL, new byte[]{(byte) c});
    }

    void sendOrient() {
        int o = (Overlay.allowed(this) ? Wire.ORIENT_CAN : 0) | (overlay != null && overlay.landscape() ? Wire.ORIENT_LAND : 0);
        if (o == sentOrient || out == null || state != LIVE) return;
        sentOrient = o;
        send(Wire.ORIENT, new byte[]{(byte) o});
    }

    /** Ajustes que cambian mientras transmite (pantalla encendida). */
    void settingsChanged() {
        if (overlay != null) overlay.set(wantLandscape, Quality.keepOn(this));
        sendOrient();
    }

    private void send(final int type, final byte[] data) {
        final OutputStream o = out;
        if (o == null) return;
        new Thread(() -> { try { Wire.write(o, type, data); } catch (Exception ignored) { } }).start();
    }

    // ───────────── video ─────────────

    private void startVideo() throws IOException {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        float scale = Math.min(1f, maxSide / (float) Math.max(m.widthPixels, m.heightPixels));
        int w = Math.max(16, Math.round(m.widthPixels * scale) / 16 * 16);
        int h = Math.max(16, Math.round(m.heightPixels * scale) / 16 * 16);

        MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_BIT_RATE, Quality.bitrate(this, w, h, fps));
        f.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 1000000L / fps * 3);
        f.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
        f.setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel31);
        if (Build.VERSION.SDK_INT >= 29) f.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, fps);
        if (Build.VERSION.SDK_INT >= 30) f.setInteger(MediaFormat.KEY_LATENCY, 0);
        f.setInteger(MediaFormat.KEY_PRIORITY, 0);

        synchronized (codecLock) {
            MediaCodec e = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            try {
                e.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            } catch (Exception bad) {
                // algunos codificadores no aceptan el nivel: se intenta sin perfil ni nivel
                f.setInteger(MediaFormat.KEY_PROFILE, 0);
                f.removeKey(MediaFormat.KEY_PROFILE);
                f.removeKey(MediaFormat.KEY_LEVEL);
                e.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            }
            Surface s = e.createInputSurface();
            e.start();
            encoder = e;
            input = s;
            videoW = w;
            videoH = h;
            if (display == null) {
                display = projection.createVirtualDisplay("iGarage Connect", w, h, m.densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, s, null, main);
            } else {
                display.resize(w, h, m.densityDpi);
                display.setSurface(s);
            }
            final MediaCodec codec = e;
            drain = new Thread(() -> drain(codec, w, h), "GarageLinkEncoder");
            drain.start();
        }
        Log.i(TAG, "Video " + w + "x" + h + " a " + fps + " fps");
    }

    private void stopVideo() {
        Thread t;
        MediaCodec e;
        Surface s;
        synchronized (codecLock) {
            t = drain; e = encoder; s = input;
            drain = null; encoder = null; input = null;
            if (display != null) display.setSurface(null);
        }
        if (e != null) { try { e.signalEndOfInputStream(); } catch (Exception ignored) { } }
        if (t != null) { try { t.join(500); } catch (InterruptedException ignored) { } }
        if (e != null) { try { e.stop(); } catch (Exception ignored) { } e.release(); }
        if (s != null) s.release();
    }

    private void restartVideo() {
        main.post(() -> {
            if (!running || state != LIVE) return;
            stopVideo();
            try { startVideo(); } catch (Exception e) {
                Log.w(TAG, "No se pudo reiniciar el video", e);
                publish(IDLE, "El celular no pudo comprimir la pantalla");
                stopSelf();
            }
        });
    }

    private void requestKeyframe() {
        synchronized (codecLock) {
            if (encoder == null) return;
            Bundle b = new Bundle();
            b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
            try { encoder.setParameters(b); } catch (Exception ignored) { }
        }
    }

    private void drain(MediaCodec codec, int w, int h) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        byte[] buf = new byte[0];
        try {
            while (running) {
                int i = codec.dequeueOutputBuffer(info, 50000);
                synchronized (codecLock) { if (encoder != codec) return; }
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec.getOutputFormat();
                    ByteArrayOutputStream c = new ByteArrayOutputStream();
                    Wire.putU16(c, w);
                    Wire.putU16(c, h);
                    for (String k : new String[]{"csd-0", "csd-1"}) {
                        ByteBuffer part = of.getByteBuffer(k);
                        if (part == null) continue;
                        byte[] b = new byte[part.remaining()];
                        part.duplicate().get(b);
                        c.write(b, 0, b.length);
                    }
                    Wire.write(out, Wire.CONFIG, c.toByteArray());
                } else if (i >= 0) {
                    try {
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
                        if (info.size <= 0 || (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0 || !visible) continue;
                        ByteBuffer data = codec.getOutputBuffer(i);
                        if (data == null) continue;
                        int n = 9 + info.size;
                        if (buf.length < n) buf = new byte[n];
                        boolean key = (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                        buf[0] = (byte) (key ? 1 : 0);
                        long pts = info.presentationTimeUs;
                        for (int k = 0; k < 8; k++) buf[1 + k] = (byte) (pts >>> (56 - 8 * k));
                        data.position(info.offset);
                        data.limit(info.offset + info.size);
                        data.get(buf, 9, info.size);
                        byte[] frame = new byte[n];
                        System.arraycopy(buf, 0, frame, 0, n);
                        Wire.write(out, Wire.FRAME, frame);
                    } finally {
                        try { codec.releaseOutputBuffer(i, false); } catch (Exception ignored) { }
                    }
                }
            }
        } catch (Exception e) {
            if (running) Log.w(TAG, "El codificador se detuvo: " + e);
        }
    }

    /** Al girar el celular la pantalla cambia de forma: se vuelve a armar el video con el tamaño nuevo. */
    private void watchRotation() {
        final DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        final Display d = dm.getDisplay(Display.DEFAULT_DISPLAY);
        lastRotation = d.getRotation();
        rotationWatch = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int id) { }
            @Override public void onDisplayRemoved(int id) { }
            @Override public void onDisplayChanged(int id) {
                if (id != Display.DEFAULT_DISPLAY) return;
                int r = d.getRotation();
                if (r == lastRotation) return;
                boolean flipped = (r % 2) != (lastRotation % 2);
                lastRotation = r;
                if (flipped) restartVideo();
                sendOrient();
            }
        };
        dm.registerDisplayListener(rotationWatch, main);
    }

    // ───────────── cierre ─────────────

    @Override public void onDestroy() {
        boolean was = running;
        running = false;
        instance = null;
        TouchService.setOnChange(null);
        if (rotationWatch != null) ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(rotationWatch);
        final OutputStream o = out;
        final Socket s = socket;
        out = null;
        new Thread(() -> {
            if (o != null) { try { Wire.write(o, Wire.BYE, null); } catch (Exception ignored) { } }
            try { if (s != null) s.close(); } catch (Exception ignored) { }
        }).start();
        stopVideo();
        if (display != null) { display.release(); display = null; }
        if (projection != null) { try { projection.stop(); } catch (Exception ignored) { } projection = null; }
        if (overlay != null) overlay.remove();
        sentCtrl = sentOrient = -1;
        rttMs = -1;
        carVisible = false;
        pairCode = "";
        if (was && state != IDLE) publish(IDLE, "Transmisión detenida");
        else changed();
        super.onDestroy();
    }

    // ───────────── avisos ─────────────

    private void publish(int st, String text) {
        state = st;
        status = text;
        changed();
    }

    private static void changed() {
        new Handler(Looper.getMainLooper()).post(() -> { Listener l = listener; if (l != null) l.onCastState(); });
    }

    private Notification notification(String title, String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Transmisión a la pantalla", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, CastService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setContentTitle(title).setContentText(text).setSmallIcon(android.R.drawable.ic_menu_upload)
                .setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Detener", stop).build());
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private void notify(String title, String text) {
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, notification(title, text)); } catch (Exception ignored) { }
    }

    private void remember(String host, int port, String name) {
        getSharedPreferences("link", Context.MODE_PRIVATE).edit()
                .putString("last_host", host).putInt("last_port", port).putString("last_name", name).apply();
    }

    private String deviceName() {
        String n = null;
        try { n = android.provider.Settings.Global.getString(getContentResolver(), "device_name"); } catch (Exception ignored) { }
        if (n == null || n.trim().isEmpty()) n = Build.MANUFACTURER + " " + Build.MODEL;
        return n.trim();
    }

    /** La pantalla rechazó la conexión, con un motivo que se puede explicar. */
    private static final class Refused extends IOException {
        Refused(int why) {
            super(why == Wire.R_BUSY ? "La pantalla ya está mostrando otro celular"
                    : why == Wire.R_VERSION ? "Actualiza iGARAGE y iGarage Connect a la última versión"
                    : why == Wire.R_DENIED ? "En la pantalla del carro no se permitió este celular"
                    : "La pantalla no aceptó esta app");
        }
    }
}
