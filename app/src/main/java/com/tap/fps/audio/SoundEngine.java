package com.tap.fps.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.SoundPool;
import com.tap.fps.save.GameSettings;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SoundEngine {
    public enum Sfx {
        RIFLE, SMG, SHOTGUN, DMR, LMG, SNIPER, PISTOL,
        RELOAD, FOOTSTEP, HIT_MARKER, HEADSHOT, IMPACT_METAL,
        EQUIP_SHIELD, EQUIP_SCAN, EQUIP_HEAL, EQUIP_DECOY,
        OBJECTIVE, UI_CLICK, VICTORY, DEFEAT
    }

    private static final int SAMPLE_RATE = 22050;
    private final Context context;
    private final Object poolLock = new Object();
    private volatile SoundPool soundPool;
    private final Map<Sfx, Integer> soundIds = new EnumMap<>(Sfx.class);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean ready = false;
    private volatile boolean released = false;

    private volatile float masterVol = 0.9f;
    private volatile float musicVol = 0.45f;
    private volatile float sfxVol = 0.9f;
    private volatile float voiceVol = 0.85f;

    private Thread musicThread;
    private volatile boolean musicPlaying = false;
    private volatile boolean inCombatMusic = false;

    public SoundEngine(Context context) {
        this.context = context.getApplicationContext();
        executor.execute(this::generateAllSounds);
    }

    public void applySettings(GameSettings s) {
        if (s == null) return;
        this.masterVol = s.masterVolume;
        this.musicVol = s.musicVolume;
        this.sfxVol = s.sfxVolume;
        this.voiceVol = s.voiceVolume;
    }

    public void setCombatMusic(boolean combat) {
        this.inCombatMusic = combat;
    }

    private void generateAllSounds() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            Thread.sleep(1100);
        } catch (InterruptedException e) {
            return;
        }
        if (released) return;
        SoundPool pool;
        synchronized (poolLock) {
            if (released) return;
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            pool = new SoundPool.Builder()
                    .setMaxStreams(16)
                    .setAudioAttributes(attrs)
                    .build();
            soundPool = pool;
        }

        File cacheDir = new File(context.getCacheDir(), "sfx");
        if (!cacheDir.exists()) //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();

        for (Sfx sfx : Sfx.values()) {
            if (released) return;
            try {
                File wav = new File(cacheDir, sfx.name().toLowerCase() + ".wav");
                if (!wav.exists() || wav.length() < 44) {
                    short[] pcm = synthesize(sfx);
                    writeWav(wav, pcm, SAMPLE_RATE);
                }
                synchronized (poolLock) {
                    if (released || soundPool == null) return;
                    int id = soundPool.load(wav.getAbsolutePath(), 1);
                    soundIds.put(sfx, id);
                }
            } catch (Exception ignored) {
            }
        }
        ready = true;
    }

    public void play(Sfx sfx) {
        play(sfx, 1.0f, 1.0f, 1.0f);
    }

    public void play(Sfx sfx, float leftGain, float rightGain, float rate) {
        if (!ready || released) return;
        Integer id = soundIds.get(sfx);
        if (id == null) return;
        float base = masterVol * (sfx == Sfx.VICTORY || sfx == Sfx.DEFEAT || sfx == Sfx.OBJECTIVE ? voiceVol : sfxVol);
        float l = Math.max(0f, Math.min(1f, leftGain * base));
        float r = Math.max(0f, Math.min(1f, rightGain * base));
        if (l < 0.01f && r < 0.01f) return;
        synchronized (poolLock) {
            if (released || soundPool == null) return;
            soundPool.play(id, l, r, 1, 0, Math.max(0.5f, Math.min(2.0f, rate)));
        }
    }

    public void playSpatial(Sfx sfx, float sx, float sy, float sz,
                            float lx, float ly, float lz, float listenerYawRad, float maxDist) {
        float dx = sx - lx;
        float dy = sy - ly;
        float dz = sz - lz;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > maxDist) return;
        float atten = 1f - (dist / maxDist);
        atten = atten * atten;

        float rightX = (float) Math.cos(listenerYawRad);
        float rightZ = (float) -Math.sin(listenerYawRad);
        float nx = dist > 0.001f ? dx / dist : 0f;
        float nz = dist > 0.001f ? dz / dist : 0f;
        float pan = nx * rightX + nz * rightZ; // -1 left .. +1 right
        float leftGain = atten * (pan > 0f ? 1f - pan * 0.65f : 1f);
        float rightGain = atten * (pan < 0f ? 1f + pan * 0.65f : 1f);
        play(sfx, leftGain, rightGain, 0.96f + (float) (Math.random() * 0.08));
    }

    public void startMusic() {
        if (musicPlaying || released) return;
        musicPlaying = true;
        musicThread = new Thread(this::runMusicLoop, "FrontlineMusic");
        musicThread.setDaemon(true);
        musicThread.start();
    }

    public void stopMusic() {
        musicPlaying = false;
        if (musicThread != null) {
            musicThread.interrupt();
            musicThread = null;
        }
    }

    private void runMusicLoop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        int bufSize = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        bufSize = Math.max(bufSize, SAMPLE_RATE / 4);
        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bufSize * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();
            short[] chunk = new short[1024];
            double phase = 0.0;
            long sampleIndex = 0;
            // Tactical minor progression (D2, Bb1, C2, A1)
            double[] roots = {73.42, 58.27, 65.41, 55.00};
            while (musicPlaying && !released) {
                float vol = masterVol * musicVol * (inCombatMusic ? 0.55f : 0.72f);
                for (int i = 0; i < chunk.length; i++) {
                    double t = (double) sampleIndex / SAMPLE_RATE;
                    int bar = (int) (t / 3.2) % roots.length;
                    double root = roots[bar];
                    double pulseRate = inCombatMusic ? 2.5 : 0.625;
                    double env = 0.55 + 0.45 * Math.sin(2.0 * Math.PI * pulseRate * t);
                    double pad = Math.sin(2.0 * Math.PI * root * t) * 0.45
                            + Math.sin(2.0 * Math.PI * root * 1.5 * t) * 0.25
                            + Math.sin(2.0 * Math.PI * root * 2.0 * t + phase) * 0.12;
                    if (inCombatMusic) {
                        double kickBeat = (t * 2.0) % 1.0;
                        double kick = Math.exp(-kickBeat * 14.0) * Math.sin(2.0 * Math.PI * (90.0 - kickBeat * 50.0) * kickBeat) * 0.35;
                        pad += kick;
                    }
                    double val = pad * env * vol * 0.45;
                    int s = (int) Math.max(-32760, Math.min(32760, val * 32760));
                    chunk[i] = (short) s;
                    sampleIndex++;
                }
                phase += 0.03;
                track.write(chunk, 0, chunk.length);
            }
        } catch (Throwable ignored) {
        } finally {
            if (track != null) {
                try {
                    track.stop();
                    track.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private short[] synthesize(Sfx sfx) {
        Random rnd = new Random(sfx.ordinal() * 7919L + 17L);
        switch (sfx) {
            case RIFLE: return gunShot(rnd, 0.14f, 180f, 70f, 0.85f);
            case SMG: return gunShot(rnd, 0.085f, 260f, 110f, 0.68f);
            case SHOTGUN: return gunShot(rnd, 0.26f, 120f, 42f, 1.0f);
            case DMR: return gunShot(rnd, 0.18f, 210f, 65f, 0.92f);
            case LMG: return gunShot(rnd, 0.15f, 155f, 55f, 0.90f);
            case SNIPER: return gunShot(rnd, 0.34f, 160f, 38f, 1.0f);
            case PISTOL: return gunShot(rnd, 0.10f, 290f, 125f, 0.72f);
            case RELOAD: return metallicClick(rnd, 0.22f);
            case FOOTSTEP: return footstep(rnd, 0.09f);
            case HIT_MARKER: return toneSweep(0.055f, 1600f, 2200f, 0.45f);
            case HEADSHOT: return dualChime(0.16f, 1320f, 1980f, 0.65f);
            case IMPACT_METAL: return metallicClick(rnd, 0.09f);
            case EQUIP_SHIELD: return toneSweep(0.28f, 260f, 620f, 0.6f);
            case EQUIP_SCAN: return dualChime(0.32f, 760f, 1520f, 0.55f);
            case EQUIP_HEAL: return dualChime(0.30f, 520f, 780f, 0.55f);
            case EQUIP_DECOY: return toneSweep(0.20f, 920f, 340f, 0.55f);
            case OBJECTIVE: return dualChime(0.35f, 660f, 990f, 0.68f);
            case UI_CLICK: return toneSweep(0.045f, 900f, 1250f, 0.32f);
            case VICTORY: return fanfare(true);
            case DEFEAT: return fanfare(false);
        }
        return toneSweep(0.05f, 500f, 500f, 0.2f);
    }

    private short[] gunShot(Random rnd, float dur, float startHz, float endHz, float gain) {
        int n = (int) (SAMPLE_RATE * dur);
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / n;
            float env = (float) Math.exp(-t * 9.5);
            float punchEnv = (float) Math.exp(-t * 24.0);
            float freq = startHz + (endHz - startHz) * t;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double noise = (rnd.nextDouble() * 2.0 - 1.0) * env * 0.72;
            double punch = Math.sin(phase) * punchEnv * 0.85;
            double s = (noise + punch) * gain;
            out[i] = (short) Math.max(-32760, Math.min(32760, s * 28000));
        }
        return out;
    }

    private short[] metallicClick(Random rnd, float dur) {
        int n = (int) (SAMPLE_RATE * dur);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / n;
            float click1 = (float) Math.exp(-Math.abs(t - 0.15f) * 48f);
            float click2 = (float) Math.exp(-Math.abs(t - 0.68f) * 40f);
            double wave = Math.sin(2.0 * Math.PI * 1150f * i / SAMPLE_RATE) * 0.45
                    + (rnd.nextDouble() * 2.0 - 1.0) * 0.55;
            out[i] = (short) Math.max(-32760, Math.min(32760, wave * (click1 + click2) * 20000));
        }
        return out;
    }

    private short[] footstep(Random rnd, float dur) {
        int n = (int) (SAMPLE_RATE * dur);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / n;
            float env = (float) Math.exp(-t * 20f);
            double thud = Math.sin(2.0 * Math.PI * (95f - t * 40f) * i / SAMPLE_RATE) * 0.6;
            double grit = (rnd.nextDouble() * 2.0 - 1.0) * 0.35;
            out[i] = (short) Math.max(-32760, Math.min(32760, (thud + grit) * env * 13000));
        }
        return out;
    }

    private short[] toneSweep(float dur, float f0, float f1, float gain) {
        int n = (int) (SAMPLE_RATE * dur);
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / n;
            float env = (1f - t) * (t < 0.08f ? t / 0.08f : 1f);
            double f = f0 + (f1 - f0) * t;
            phase += 2.0 * Math.PI * f / SAMPLE_RATE;
            out[i] = (short) Math.max(-32760, Math.min(32760, Math.sin(phase) * env * gain * 26000));
        }
        return out;
    }

    private short[] dualChime(float dur, float f0, float f1, float gain) {
        int n = (int) (SAMPLE_RATE * dur);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / n;
            float freq = t < 0.42f ? f0 : f1;
            float env = (float) Math.exp(-(t < 0.42f ? t : t - 0.42f) * 7.5);
            double w = Math.sin(2.0 * Math.PI * freq * i / SAMPLE_RATE)
                    + 0.3 * Math.sin(4.0 * Math.PI * freq * i / SAMPLE_RATE);
            out[i] = (short) Math.max(-32760, Math.min(32760, w * env * gain * 18000));
        }
        return out;
    }

    private short[] fanfare(boolean win) {
        float[] notes = win ? new float[]{440f, 554.37f, 659.25f, 880f}
                : new float[]{329.63f, 293.66f, 261.63f, 220f};
        int n = (int) (SAMPLE_RATE * 0.72f);
        short[] out = new short[n];
        int step = n / notes.length;
        for (int i = 0; i < n; i++) {
            int idx = Math.min(notes.length - 1, i / step);
            float local = (float) (i % step) / step;
            float env = (float) Math.exp(-local * 3.8);
            double w = Math.sin(2.0 * Math.PI * notes[idx] * i / SAMPLE_RATE) * 0.75
                    + Math.sin(4.0 * Math.PI * notes[idx] * i / SAMPLE_RATE) * 0.25;
            out[i] = (short) Math.max(-32760, Math.min(32760, w * env * 19000));
        }
        return out;
    }

    private static void writeWav(File file, short[] pcm, int sampleRate) throws Exception {
        int dataSize = pcm.length * 2;
        ByteBuffer hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        hdr.put("RIFF".getBytes());
        hdr.putInt(36 + dataSize);
        hdr.put("WAVE".getBytes());
        hdr.put("fmt ".getBytes());
        hdr.putInt(16);
        hdr.putShort((short) 1);
        hdr.putShort((short) 1);
        hdr.putInt(sampleRate);
        hdr.putInt(sampleRate * 2);
        hdr.putShort((short) 2);
        hdr.putShort((short) 16);
        hdr.put("data".getBytes());
        hdr.putInt(dataSize);

        ByteBuffer data = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN);
        for (short s : pcm) data.putShort(s);

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(hdr.array());
            fos.write(data.array());
        }
    }

    public void release() {
        released = true;
        stopMusic();
        synchronized (poolLock) {
            if (soundPool != null) {
                soundPool.release();
                soundPool = null;
            }
        }
        executor.shutdownNow();
    }
}
