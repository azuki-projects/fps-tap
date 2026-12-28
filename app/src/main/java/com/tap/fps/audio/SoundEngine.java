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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class SoundEngine {
    public enum Sfx {
        RIFLE, RIFLE_PULSE, SMG, SHOTGUN, SHOTGUN_AUTO, DMR, LMG, SNIPER, RAIL_SNIPER, PISTOL,
        RIFLE_SUPPRESSED, SMG_SUPPRESSED, PISTOL_SUPPRESSED, SNIPER_SUPPRESSED,
        RELOAD, FOOTSTEP, HIT_MARKER, HEADSHOT, IMPACT_METAL,
        EQUIP_SHIELD, EQUIP_SCAN, EQUIP_HEAL, EQUIP_DECOY,
        OBJECTIVE, UI_CLICK, VICTORY, DEFEAT;

        public boolean isGunShot() {
            return ordinal() <= SNIPER_SUPPRESSED.ordinal();
        }
    }

    private static final int SAMPLE_RATE = GunAudioSynth.SAMPLE_RATE;
    private static final String CACHE_DIR_NAME = "sfx_v3";

    private final Context context;
    private final Object poolLock = new Object();
    private volatile SoundPool soundPool;
    private final Map<Sfx, int[]> soundVariants = new EnumMap<>(Sfx.class);
    private final Map<Sfx, AtomicInteger> variantCursor = new EnumMap<>(Sfx.class);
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
        for (Sfx s : Sfx.values()) {
            variantCursor.put(s, new AtomicInteger(0));
        }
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

    private int variationCountFor(Sfx sfx) {
        switch (sfx) {
            case RIFLE:
            case RIFLE_PULSE:
            case SMG:
            case SHOTGUN:
            case SHOTGUN_AUTO:
            case DMR:
            case LMG:
            case SNIPER:
            case RAIL_SNIPER:
            case PISTOL:
            case FOOTSTEP:
            case IMPACT_METAL:
                return 3;
            default:
                return 1;
        }
    }

    private void generateAllSounds() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            // Defer creation so initial SurfaceSyncGroup completes well under 1000ms.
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
                    .setMaxStreams(24)
                    .setAudioAttributes(attrs)
                    .build();
            soundPool = pool;
        }

        File cacheDir = new File(context.getCacheDir(), CACHE_DIR_NAME);
        if (!cacheDir.exists()) //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();

        // Remove legacy low-fi sfx cache if present
        File oldDir = new File(context.getCacheDir(), "sfx");
        if (oldDir.isDirectory()) {
            File[] oldFiles = oldDir.listFiles();
            if (oldFiles != null) {
                for (File f : oldFiles) //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
            //noinspection ResultOfMethodCallIgnored
            oldDir.delete();
        }

        for (Sfx sfx : Sfx.values()) {
            if (released) return;
            int count = variationCountFor(sfx);
            int[] ids = new int[count];
            int loaded = 0;
            for (int v = 0; v < count; v++) {
                if (released) return;
                try {
                    File wav = new File(cacheDir, sfx.name().toLowerCase() + "_v" + v + ".wav");
                    if (!wav.exists() || wav.length() < 44) {
                        short[] pcm = GunAudioSynth.synthesize(sfx, v);
                        writeWav(wav, pcm, SAMPLE_RATE);
                    }
                    synchronized (poolLock) {
                        if (released || soundPool == null) return;
                        ids[loaded++] = soundPool.load(wav.getAbsolutePath(), 1);
                    }
                } catch (Exception ignored) {
                }
            }
            if (loaded > 0) {
                int[] trimmed = loaded == count ? ids : java.util.Arrays.copyOf(ids, loaded);
                synchronized (poolLock) {
                    soundVariants.put(sfx, trimmed);
                }
                // Flip ready right after the primary sounds are loaded so audio responds immediately.
                if (!ready && sfx == Sfx.PISTOL) {
                    ready = true;
                }
            }
        }
        ready = true;
    }

    public void play(Sfx sfx) {
        float rate = sfx.isGunShot() ? (0.97f + (float) (Math.random() * 0.06)) : 1.0f;
        play(sfx, 1.0f, 1.0f, rate);
    }

    public void play(Sfx sfx, float leftGain, float rightGain, float rate) {
        if (!ready || released) return;
        int id = nextVariantId(sfx);
        if (id == 0) return;
        float base = masterVol * (sfx == Sfx.VICTORY || sfx == Sfx.DEFEAT || sfx == Sfx.OBJECTIVE ? voiceVol : sfxVol);
        float l = Math.max(0f, Math.min(1f, leftGain * base));
        float r = Math.max(0f, Math.min(1f, rightGain * base));
        if (l < 0.01f && r < 0.01f) return;
        int priority = sfx.isGunShot() ? 2 : (sfx == Sfx.HEADSHOT ? 3 : 1);
        synchronized (poolLock) {
            if (released || soundPool == null) return;
            soundPool.play(id, l, r, priority, 0, Math.max(0.5f, Math.min(2.0f, rate)));
        }
    }

    private int nextVariantId(Sfx sfx) {
        int[] ids;
        synchronized (poolLock) {
            ids = soundVariants.get(sfx);
        }
        if (ids == null || ids.length == 0) return 0;
        AtomicInteger cursor = variantCursor.get(sfx);
        int idx = cursor == null ? 0 : Math.floorMod(cursor.getAndIncrement(), ids.length);
        return ids[idx];
    }

    public void playSpatial(Sfx sfx, float sx, float sy, float sz,
                            float lx, float ly, float lz, float listenerYawRad, float maxDist) {
        float dx = sx - lx;
        float dy = sy - ly;
        float dz = sz - lz;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > maxDist) return;

        float norm = dist / maxDist;
        // Gunfire carries farther and drops in pitch slightly at distance for outdoor depth
        float atten = sfx.isGunShot()
                ? (float) Math.pow(1f - norm, 1.55)
                : (1f - norm) * (1f - norm);

        float rightX = (float) Math.cos(listenerYawRad);
        float rightZ = (float) -Math.sin(listenerYawRad);
        float nx = dist > 0.001f ? dx / dist : 0f;
        float nz = dist > 0.001f ? dz / dist : 0f;
        float pan = nx * rightX + nz * rightZ; // -1 left .. +1 right
        float leftGain = atten * (pan > 0f ? 1f - pan * 0.72f : 1f);
        float rightGain = atten * (pan < 0f ? 1f + pan * 0.72f : 1f);

        float distPitch = sfx.isGunShot() ? (1.0f - norm * 0.14f) : 1.0f;
        float randPitch = 0.96f + (float) (Math.random() * 0.08);
        play(sfx, leftGain, rightGain, distPitch * randPitch);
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
        int musicRate = 22050;
        int bufSize = AudioTrack.getMinBufferSize(musicRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        bufSize = Math.max(bufSize, musicRate / 4);
        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(musicRate)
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
                float vol = masterVol * musicVol * (inCombatMusic ? 0.50f : 0.68f);
                for (int i = 0; i < chunk.length; i++) {
                    double t = (double) sampleIndex / musicRate;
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
                    double val = pad * env * vol * 0.42;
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
