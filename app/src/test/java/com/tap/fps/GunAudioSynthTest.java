package com.tap.fps;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.tap.fps.audio.GunAudioSynth;
import com.tap.fps.audio.SoundEngine;
import org.junit.Test;

public class GunAudioSynthTest {

    @Test
    public void allSfxSynthesizeCleanlyWithoutClipping() {
        for (SoundEngine.Sfx sfx : SoundEngine.Sfx.values()) {
            short[] pcm = GunAudioSynth.synthesize(sfx, 0);
            assertTrue("Empty PCM for " + sfx, pcm.length > GunAudioSynth.SAMPLE_RATE / 40);
            double sumSq = 0;
            int maxAbs = 0;
            for (short s : pcm) {
                int a = Math.abs(s);
                if (a > maxAbs) maxAbs = a;
                sumSq += (double) s * s;
            }
            double rms = Math.sqrt(sumSq / pcm.length);
            assertTrue("Silent PCM for " + sfx, rms > 200.0);
            assertTrue("Peak too low for " + sfx + ": " + maxAbs, maxAbs > 8000);
            assertTrue("Clipped PCM for " + sfx + ": " + maxAbs, maxAbs <= 32760);
        }
    }

    @Test
    public void gunVariationsAreDistinct() {
        short[] v0 = GunAudioSynth.synthesize(SoundEngine.Sfx.RIFLE, 0);
        short[] v1 = GunAudioSynth.synthesize(SoundEngine.Sfx.RIFLE, 1);
        short[] v2 = GunAudioSynth.synthesize(SoundEngine.Sfx.RIFLE, 2);
        long diff01 = 0, diff12 = 0;
        int len = Math.min(v0.length, Math.min(v1.length, v2.length));
        for (int i = 0; i < len; i++) {
            diff01 += Math.abs(v0[i] - v1[i]);
            diff12 += Math.abs(v1[i] - v2[i]);
        }
        assertTrue("Variations 0 and 1 should differ", diff01 / len > 50);
        assertTrue("Variations 1 and 2 should differ", diff12 / len > 50);
    }

    @Test
    public void acousticHierarchyMatchesFirearmClasses() {
        short[] smg = GunAudioSynth.synthesize(SoundEngine.Sfx.SMG, 0);
        short[] rifle = GunAudioSynth.synthesize(SoundEngine.Sfx.RIFLE, 0);
        short[] suppressed = GunAudioSynth.synthesize(SoundEngine.Sfx.RIFLE_SUPPRESSED, 0);
        short[] sniper = GunAudioSynth.synthesize(SoundEngine.Sfx.SNIPER, 0);
        short[] rail = GunAudioSynth.synthesize(SoundEngine.Sfx.RAIL_SNIPER, 0);

        assertTrue("Sniper should have longer tail than SMG", sniper.length > smg.length * 2);
        assertTrue("Rail sniper should have substantial tail", rail.length > rifle.length);
        assertTrue("Suppressed rifle should be quieter than unsuppressed", peakOf(suppressed) < peakOf(rifle));
        assertTrue("Sniper should be classified as gunshot", SoundEngine.Sfx.SNIPER_SUPPRESSED.isGunShot());
        assertFalse("Reload should not be classified as gunshot", SoundEngine.Sfx.RELOAD.isGunShot());
    }

    private static int peakOf(short[] pcm) {
        int m = 0;
        for (short s : pcm) m = Math.max(m, Math.abs(s));
        return m;
    }
}
