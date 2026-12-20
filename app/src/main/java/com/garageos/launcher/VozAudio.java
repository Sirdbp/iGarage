package com.garageos.launcher;

import android.annotation.TargetApi;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaRecorder;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Audio del asistente de voz con el códec Opus que trae Android (MediaCodec, sin librerías):
 * micrófono → Opus 16 kHz mono (Android 10+), y Opus del servidor → parlantes (Android 5+).
 */
@TargetApi(29)
final class VozAudio {
    interface Packet { void on(byte[] opus); void level(int peak20ms); }

    static final int MIC_RATE = 16000;

    static boolean supported() { return android.os.Build.VERSION.SDK_INT >= 29; }

    // ───────────── micrófono → Opus ─────────────

    private volatile boolean micOn;
    private Thread micThread;

    /** Empieza a grabar; cada paquete Opus llega a cb desde un hilo propio. */
    synchronized void startMic(final Packet cb) {
        if (micOn) return;
        Thread old = micThread;   // que el micrófono anterior termine de soltarse antes de abrir otro
        if (old != null) try { old.join(500); } catch (InterruptedException ignored) { }
        micOn = true;
        micThread = new Thread(new Runnable() { public void run() { micLoop(cb); } }, "voz-mic");
        micThread.start();
    }

    synchronized void stopMic() { micOn = false; }

    boolean micRunning() { return micOn; }

    // Lint (MissingPermission): Voz.start pide RECORD_AUDIO antes de llegar aquí; si falta, AudioRecord falla y se atrapa
    @android.annotation.SuppressLint("MissingPermission")
    private void micLoop(Packet cb) {
        AudioRecord rec = null;
        MediaCodec enc = null;
        try {
            int min = AudioRecord.getMinBufferSize(MIC_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, MIC_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, Math.max(min, MIC_RATE * 2 / 5));
            MediaFormat f = MediaFormat.createAudioFormat("audio/opus", MIC_RATE, 1);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 24000);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 640 * 3);
            enc = MediaCodec.createEncoderByType("audio/opus");
            enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();
            rec.startRecording();
            byte[] pcm = new byte[640];   // 20 ms
            int peak = 0, chunks = 0;
            Voz.log("micrófono abierto: " + rec.getRecordingState() + " codificador " + enc.getName());
            long samples = 0;
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            while (micOn) {
                int n = rec.read(pcm, 0, pcm.length);
                if (n <= 0) continue;
                int pk20 = 0;
                for (int i = 0; i + 1 < n; i += 2) { int v = Math.abs((short) ((pcm[i] & 0xFF) | (pcm[i + 1] << 8))); if (v > pk20) pk20 = v; }
                if (pk20 > peak) peak = pk20;
                cb.level(pk20);
                if (++chunks % 250 == 0) { Voz.log("micrófono: pico " + peak + " de 32767 en los últimos 5 s"); peak = 0; }
                int ix = enc.dequeueInputBuffer(40000);
                if (ix >= 0) {
                    ByteBuffer ib = enc.getInputBuffer(ix);
                    ib.clear();
                    ib.put(pcm, 0, Math.min(n, ib.remaining()));
                    enc.queueInputBuffer(ix, 0, n, samples * 1000000L / MIC_RATE, 0);
                    samples += n / 2;
                }
                drainEnc(enc, bi, cb);
            }
        } catch (Throwable e) {
            Voz.log("micrófono: " + e);
        } finally {
            micOn = false;
            try { if (rec != null) { rec.stop(); rec.release(); } } catch (Throwable ignored) { Guard.soft(ignored); }
            try { if (enc != null) { enc.stop(); enc.release(); } } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }

    private static void drainEnc(MediaCodec enc, MediaCodec.BufferInfo bi, Packet cb) {
        while (true) {
            int ox = enc.dequeueOutputBuffer(bi, 0);
            if (ox < 0) return;
            ByteBuffer ob = enc.getOutputBuffer(ox);
            byte[] pk = new byte[bi.size];
            ob.position(bi.offset);
            ob.get(pk);
            if ((bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bi.size > 0) cb.on(pk);
            enc.releaseOutputBuffer(ox, false);
        }
    }

    // ───────────── Opus del servidor → parlantes ─────────────

    private final LinkedBlockingQueue<byte[]> playQ = new LinkedBlockingQueue<>();
    private volatile boolean playOn;
    private volatile int playRate = 24000;
    private Thread playThread;
    private static final byte[] FLUSH = new byte[0];

    /** Prepara la reproducción a la frecuencia que anunció el servidor. */
    synchronized void startPlayer(int rate) {
        if (playOn) return;
        playRate = rate > 0 ? rate : 24000;
        playOn = true;
        playQ.clear();
        playThread = new Thread(new Runnable() { public void run() { playLoop(); } }, "voz-play");
        playThread.start();
    }

    void play(byte[] opus) { if (playOn) playQ.offer(opus); }

    /** Descarta lo que falte por sonar (el usuario interrumpió). */
    void flush() { playQ.clear(); playQ.offer(FLUSH); }

    synchronized void stopPlayer() {
        playOn = false;
        playQ.offer(FLUSH);
    }

    private void playLoop() {
        MediaCodec dec = null;
        AudioTrack track = null;
        int trackRate = 0, trackCh = 0;
        try {
            MediaFormat f = MediaFormat.createAudioFormat("audio/opus", playRate, 1);
            byte[] head = new byte[19];
            ByteBuffer hb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
            hb.put("OpusHead".getBytes("US-ASCII")).put((byte) 1).put((byte) 1).putShort((short) 0).putInt(playRate)
                .putShort((short) 0).put((byte) 0);
            f.setByteBuffer("csd-0", ByteBuffer.wrap(head));
            f.setByteBuffer("csd-1", ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(0, 0L));
            f.setByteBuffer("csd-2", ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(0, 80000000L));
            dec = MediaCodec.createDecoderByType("audio/opus");
            dec.configure(f, null, null, 0);
            dec.start();
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            long pts = 0;
            int outRate = 48000, outCh = 1;
            while (playOn) {
                byte[] pk = playQ.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (pk == FLUSH) {
                    if (track != null) { try { track.pause(); track.flush(); track.play(); } catch (Throwable ignored) { Guard.soft(ignored); } }
                    continue;
                }
                if (pk != null) {
                    int ix = dec.dequeueInputBuffer(20000);
                    if (ix >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(ix);
                        ib.clear();
                        ib.put(pk, 0, Math.min(pk.length, ib.remaining()));
                        dec.queueInputBuffer(ix, 0, pk.length, pts, 0);
                        pts += 60000;
                    }
                }
                while (true) {
                    int ox = dec.dequeueOutputBuffer(bi, 0);
                    if (ox == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat of = dec.getOutputFormat();
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) outRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) outCh = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        continue;
                    }
                    if (ox < 0) break;
                    if (bi.size > 0) {
                        if (track == null || trackRate != outRate || trackCh != outCh) {
                            if (track != null) track.release();
                            int chm = outCh == 2 ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO;
                            int min = AudioTrack.getMinBufferSize(outRate, chm, AudioFormat.ENCODING_PCM_16BIT);
                            track = new AudioTrack(AudioManager.STREAM_MUSIC, outRate, chm, AudioFormat.ENCODING_PCM_16BIT,
                                Math.max(min, outRate / 2), AudioTrack.MODE_STREAM);
                            track.play();
                            trackRate = outRate;
                            trackCh = outCh;
                        }
                        ByteBuffer ob = dec.getOutputBuffer(ox);
                        byte[] pcm = new byte[bi.size];
                        ob.position(bi.offset);
                        ob.get(pcm);
                        track.write(pcm, 0, pcm.length);
                    }
                    dec.releaseOutputBuffer(ox, false);
                }
            }
        } catch (Throwable e) {
            Voz.log("parlante: " + e);
        } finally {
            playOn = false;
            try { if (track != null) { track.stop(); track.release(); } } catch (Throwable ignored) { Guard.soft(ignored); }
            try { if (dec != null) { dec.stop(); dec.release(); } } catch (Throwable ignored) { Guard.soft(ignored); }
        }
    }
}
