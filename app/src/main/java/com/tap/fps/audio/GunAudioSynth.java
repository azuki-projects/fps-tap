package com.tap.fps.audio;

import java.util.Random;

/**
 * 44.1 kHz multi-layer physically modeled firearm & tactical foley synthesizer.
 * Models the real acoustic layers found in ballistic spectrogram analyses:
 *  1. Supersonic ballistic N-wave crack (2.5-10 kHz)
 *  2. Friedlander muzzle-blast overpressure & rarefaction wave
 *  3. Sub-bass chest thump / concussive punch (28-115 Hz)
 *  4. Barrel / chamber resonant formants unique to caliber & bore length
 *  5. Mechanical bolt, slide, feed-tray, pump-rack & bolt-throw cycling
 *  6. Delayed brass shell casing clink on concrete
 *  7. Urban concrete slapback reflections & decaying outdoor reverb tail
 *  8. Analog microphone saturation (soft-clip tanh) + parallel compression
 */
public final class GunAudioSynth {
    public static final int SAMPLE_RATE = 44100;

    private GunAudioSynth() {}

    /** Acoustic blueprint for one firearm class/variant. */
    private static final class GunProfile {
        final float totalDur;
        final float blastDurMs;      // Muzzle blast positive phase (1.5-10ms)
        final float bodyDecay;       // Main blast envelope decay rate
        final float subStartHz;      // Low-end concussive sweep start
        final float subEndHz;        // Low-end sweep floor
        final float subDecay;        // Sub envelope speed
        final float subGain;
        final float crackGain;       // Supersonic N-wave whip-crack level
        final float crackMs;         // Crack burst length
        final float crackFreqHz;     // Bandpass center for crack snap
        final float crackOffsetMs;   // Micro-timing before/after blast peak
        final float boreFreq1;       // Primary barrel/chamber resonance Hz
        final float boreFreq2;       // Secondary metallic harmonic Hz
        final float boreGain;
        final float bodyLpfHz;       // Muzzle roar brightness
        final float tailGain;        // Outdoor echo/reverb tail level
        final float tailDecay;       // Tail fade rate (lower = longer canyon tail)
        final float tailLpfHz;       // Tail air absorption
        final float mechDelayMs;     // Bolt/slide cycling delay
        final float mechGain;
        final float mechStyle;       // 0=rapid bolt, 1=heavy slide, 2=pump rack, 3=bolt throw, 4=belt rattle
        final float shellDelayMs;    // Brass casing floor clink delay (0 = none)
        final float shellGain;
        final float drive;           // Analog saturation drive
        final float targetPeak;
        final boolean suppressed;
        final boolean coilPulse;     // Rail/coilgun harmonic discharge layer

        GunProfile(float totalDur, float blastDurMs, float bodyDecay,
                   float subStartHz, float subEndHz, float subDecay, float subGain,
                   float crackGain, float crackMs, float crackFreqHz, float crackOffsetMs,
                   float boreFreq1, float boreFreq2, float boreGain, float bodyLpfHz,
                   float tailGain, float tailDecay, float tailLpfHz,
                   float mechDelayMs, float mechGain, float mechStyle,
                   float shellDelayMs, float shellGain,
                   float drive, float targetPeak, boolean suppressed, boolean coilPulse) {
            this.totalDur = totalDur;
            this.blastDurMs = blastDurMs;
            this.bodyDecay = bodyDecay;
            this.subStartHz = subStartHz;
            this.subEndHz = subEndHz;
            this.subDecay = subDecay;
            this.subGain = subGain;
            this.crackGain = crackGain;
            this.crackMs = crackMs;
            this.crackFreqHz = crackFreqHz;
            this.crackOffsetMs = crackOffsetMs;
            this.boreFreq1 = boreFreq1;
            this.boreFreq2 = boreFreq2;
            this.boreGain = boreGain;
            this.bodyLpfHz = bodyLpfHz;
            this.tailGain = tailGain;
            this.tailDecay = tailDecay;
            this.tailLpfHz = tailLpfHz;
            this.mechDelayMs = mechDelayMs;
            this.mechGain = mechGain;
            this.mechStyle = mechStyle;
            this.shellDelayMs = shellDelayMs;
            this.shellGain = shellGain;
            this.drive = drive;
            this.targetPeak = targetPeak;
            this.suppressed = suppressed;
            this.coilPulse = coilPulse;
        }
    }

    public static short[] synthesize(SoundEngine.Sfx sfx, int variant) {
        Random rnd = new Random((sfx.ordinal() + 1) * 7919L + variant * 104729L + 31L);
        switch (sfx) {
            // 5.56mm NATO tactical assault rifle (AR-15 / Kestrel-7 / Phantom-9): piercing crack + crisp bolt + bright tail
            case RIFLE:
                return renderGun(rnd, variant, new GunProfile(
                        0.68f, 3.2f, 22f,
                        165f, 52f, 26f, 0.78f,
                        0.92f, 4.5f, 3400f, 0.4f,
                        420f, 1180f, 0.36f, 5800f,
                        0.42f, 5.2f, 2300f,
                        42f, 0.34f, 0f,
                        310f, 0.08f,
                        2.7f, 0.95f, false, false));

            // Bullpup rail-assisted rifle (Valen-X Pulse): crisp 5.56 snap + high-velocity coil transient
            case RIFLE_PULSE:
                return renderGun(rnd, variant, new GunProfile(
                        0.72f, 2.8f, 24f,
                        185f, 48f, 24f, 0.84f,
                        0.98f, 4.0f, 4200f, 0.2f,
                        560f, 1620f, 0.42f, 7200f,
                        0.40f, 5.6f, 2800f,
                        36f, 0.30f, 0f,
                        280f, 0.06f,
                        2.8f, 0.95f, false, true));

            // Compact 9mm / .45 SMG: punchy tight snap, rapid bolt, minimal outdoor tail
            case SMG:
                return renderGun(rnd, variant, new GunProfile(
                        0.42f, 2.0f, 34f,
                        220f, 74f, 38f, 0.62f,
                        0.66f, 2.8f, 3900f, 0.3f,
                        610f, 1520f, 0.34f, 6400f,
                        0.22f, 8.8f, 2600f,
                        26f, 0.36f, 0f,
                        240f, 0.07f,
                        2.2f, 0.88f, false, false));

            // 12-gauge pump shotgun: huge low-mid gas blast, wide hollow boom, unmistakable pump-rack after shot
            case SHOTGUN:
                return renderGun(rnd, variant, new GunProfile(
                        1.05f, 8.5f, 12.5f,
                        128f, 34f, 15f, 1.15f,
                        0.62f, 7.2f, 2200f, 1.2f,
                        210f, 580f, 0.48f, 3600f,
                        0.58f, 3.6f, 1650f,
                        250f, 0.48f, 2f,
                        590f, 0.10f,
                        3.4f, 0.97f, false, false));

            // 12-gauge auto drum shotgun (Typhoon Auto-12): heavy chest-thumping boom, fast bolt cycle (no slow pump)
            case SHOTGUN_AUTO:
                return renderGun(rnd, variant, new GunProfile(
                        0.78f, 7.2f, 15f,
                        136f, 38f, 18f, 1.08f,
                        0.68f, 6.2f, 2450f, 0.9f,
                        245f, 690f, 0.44f, 4100f,
                        0.46f, 4.8f, 1850f,
                        72f, 0.42f, 0f,
                        350f, 0.09f,
                        3.2f, 0.96f, false, false));

            // 7.62x51mm DMR: sharp supersonic whip-crack + weighty thump + ringing brake tail
            case DMR:
                return renderGun(rnd, variant, new GunProfile(
                        0.88f, 4.4f, 17f,
                        148f, 40f, 19f, 0.96f,
                        1.00f, 5.2f, 3150f, 0.5f,
                        330f, 940f, 0.40f, 5600f,
                        0.54f, 4.1f, 2200f,
                        58f, 0.36f, 1f,
                        390f, 0.09f,
                        3.1f, 0.96f, false, false));

            // Heavy belt-fed LMG: deep barking 7.62 thump + metallic feed-tray rattle
            case LMG:
                return renderGun(rnd, variant, new GunProfile(
                        0.76f, 4.8f, 18.5f,
                        138f, 42f, 20f, 0.98f,
                        0.86f, 5.0f, 2900f, 0.6f,
                        285f, 820f, 0.42f, 4800f,
                        0.48f, 4.6f, 1950f,
                        44f, 0.46f, 4f,
                        340f, 0.08f,
                        3.3f, 0.95f, false, false));

            // .50 BMG bolt sniper (Valkyrie .50): thunderous cannon boom + violent crack + canyon tail + bolt throw
            case SNIPER:
                return renderGun(rnd, variant, new GunProfile(
                        1.35f, 6.8f, 10.5f,
                        118f, 28f, 11.5f, 1.25f,
                        1.15f, 6.5f, 2850f, 0.8f,
                        195f, 640f, 0.46f, 5400f,
                        0.72f, 2.7f, 1950f,
                        420f, 0.50f, 3f,
                        820f, 0.11f,
                        3.8f, 0.98f, false, false));

            // Rail/coilgun anti-materiel sniper (Spectre Rail / Chronos): supersonic whip + electromagnetic crack + huge sub boom
            case RAIL_SNIPER:
                return renderGun(rnd, variant, new GunProfile(
                        1.30f, 5.4f, 12.0f,
                        145f, 26f, 12.5f, 1.22f,
                        1.18f, 5.8f, 4600f, 0.2f,
                        290f, 1240f, 0.52f, 7600f,
                        0.68f, 2.9f, 2400f,
                        220f, 0.36f, 3f,
                        0f, 0f,
                        3.6f, 0.98f, false, true));

            // 9mm tactical sidearm: crisp snappy mid-high pop + sharp slide clack + short urban tail
            case PISTOL:
                return renderGun(rnd, variant, new GunProfile(
                        0.46f, 2.2f, 30f,
                        205f, 68f, 33f, 0.68f,
                        0.72f, 3.0f, 3600f, 0.5f,
                        540f, 1420f, 0.36f, 5500f,
                        0.26f, 7.6f, 2100f,
                        38f, 0.42f, 1f,
                        290f, 0.08f,
                        2.3f, 0.90f, false, false));

            // Suppressed tactical variants: muffled gas "thwip-chuff", damped crack, prominent bolt click!
            case RIFLE_SUPPRESSED:
                return renderGun(rnd, variant, new GunProfile(
                        0.32f, 2.8f, 34f,
                        155f, 62f, 36f, 0.46f,
                        0.22f, 2.2f, 2400f, 0.5f,
                        380f, 920f, 0.20f, 2200f,
                        0.12f, 12f, 1100f,
                        36f, 0.56f, 0f,
                        290f, 0.08f,
                        1.6f, 0.72f, true, false));

            case SMG_SUPPRESSED:
                return renderGun(rnd, variant, new GunProfile(
                        0.24f, 2.0f, 44f,
                        190f, 82f, 46f, 0.38f,
                        0.18f, 1.8f, 2600f, 0.4f,
                        490f, 1150f, 0.18f, 2400f,
                        0.08f, 16f, 1200f,
                        24f, 0.58f, 0f,
                        230f, 0.07f,
                        1.4f, 0.65f, true, false));

            case PISTOL_SUPPRESSED:
                return renderGun(rnd, variant, new GunProfile(
                        0.26f, 2.1f, 42f,
                        178f, 74f, 44f, 0.42f,
                        0.16f, 1.6f, 2200f, 0.5f,
                        440f, 1080f, 0.18f, 2000f,
                        0.09f, 14f, 1000f,
                        34f, 0.62f, 1f,
                        270f, 0.08f,
                        1.45f, 0.66f, true, false));

            case SNIPER_SUPPRESSED:
                return renderGun(rnd, variant, new GunProfile(
                        0.64f, 4.6f, 19f,
                        115f, 34f, 20f, 0.72f,
                        0.32f, 3.6f, 2100f, 0.6f,
                        210f, 520f, 0.24f, 1900f,
                        0.26f, 6.2f, 980f,
                        360f, 0.52f, 3f,
                        680f, 0.09f,
                        2.1f, 0.84f, true, false));

            case RELOAD: return renderReload(rnd);
            case FOOTSTEP: return renderFootstep(rnd, variant);
            case HIT_MARKER: return renderHitMarker(rnd);
            case HEADSHOT: return renderHeadshot(rnd);
            case IMPACT_METAL: return renderMetalImpact(rnd, variant);
            case EQUIP_SHIELD: return toneSweep(0.28f, 240f, 680f, 0.62f);
            case EQUIP_SCAN: return dualChime(0.32f, 780f, 1560f, 0.56f);
            case EQUIP_HEAL: return dualChime(0.30f, 520f, 820f, 0.56f);
            case EQUIP_DECOY: return toneSweep(0.22f, 980f, 320f, 0.54f);
            case OBJECTIVE: return dualChime(0.36f, 660f, 990f, 0.68f);
            case UI_CLICK: return renderUiClick(rnd);
            case VICTORY: return fanfare(true);
            case DEFEAT: return fanfare(false);
        }
        return renderUiClick(rnd);
    }

    private static short[] renderGun(Random rnd, int variant, GunProfile p) {
        int n = Math.max(1, (int) (SAMPLE_RATE * p.totalDur));
        double[] dry = new double[n];

        // Subtle organic per-shot variation so full-auto never drones robotically
        double varPitch = 0.94 + rnd.nextDouble() * 0.12;
        double varDecay = 0.93 + rnd.nextDouble() * 0.14;
        double varCrack = 0.90 + rnd.nextDouble() * 0.20;
        double blastSec = Math.max(0.0012, (p.blastDurMs * 0.001) * (0.94 + rnd.nextDouble() * 0.12));
        double crackSec = Math.max(0.0012, (p.crackMs * 0.001));
        int crackStart = Math.max(0, (int) (p.crackOffsetMs * 0.001 * SAMPLE_RATE));

        Biquad bodyLp = new Biquad();
        bodyLp.setupLowPass(p.bodyLpfHz * varPitch, 0.82, SAMPLE_RATE);

        Biquad bodyHp = new Biquad();
        bodyHp.setupHighPass(p.suppressed ? 95.0 : 52.0, 0.707, SAMPLE_RATE);

        Biquad crackBp = new Biquad();
        crackBp.setupBandPass(p.crackFreqHz * varPitch, 1.15, SAMPLE_RATE);

        Biquad bore1 = new Biquad();
        bore1.setupBandPass(p.boreFreq1 * varPitch, 3.8, SAMPLE_RATE);

        Biquad bore2 = new Biquad();
        bore2.setupBandPass(p.boreFreq2 * varPitch, 4.6, SAMPLE_RATE);

        Biquad tailLp = new Biquad();
        tailLp.setupLowPass(p.tailLpfHz, 0.707, SAMPLE_RATE);

        Biquad tailHp = new Biquad();
        tailHp.setupHighPass(130.0, 0.707, SAMPLE_RATE);

        PinkNoise pink = new PinkNoise(rnd);
        double subPhase = 0.0;
        double coilPhase = 0.0;

        // Layer 1-4: Muzzle blast + N-wave crack + sub punch + barrel resonance + outdoor tail
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;

            // Friedlander overpressure + rarefaction wave shape
            double u = t / blastSec;
            double fried;
            if (u < 1.0) {
                fried = (1.0 - u) * Math.exp(-1.1 * u);
            } else {
                double neg = u - 1.0;
                fried = -0.22 * neg * Math.exp(-1.8 * neg);
            }

            // White & pink broadband gas noise
            double wn = rnd.nextDouble() * 2.0 - 1.0;
            double pn = pink.next();
            double blastEnv = Math.exp(-t * p.bodyDecay * varDecay);
            double gasNoise = (wn * (p.suppressed ? 0.35 : 0.62) + pn * 0.72) * blastEnv;
            double body = bodyHp.process(bodyLp.process(gasNoise));

            // Supersonic ballistic N-wave crack (sharp whip-crack precursor)
            double crack = 0.0;
            if (i >= crackStart) {
                double tc = (i - crackStart) / (double) SAMPLE_RATE;
                double cEnv = Math.exp(-tc / (crackSec * 0.45));
                // Sawtooth-like pressure discontinuity gives authentic "snap"
                double nWave = (tc < crackSec * 0.35) ? (1.0 - 2.0 * tc / (crackSec * 0.35)) : 0.0;
                double crackSrc = (wn * 0.85 + nWave * 0.55) * cEnv;
                crack = crackBp.process(crackSrc) * p.crackGain * varCrack;
                // Add tiny crisp air-tear over 8 kHz for unsuppressed rounds
                if (!p.suppressed && tc < 0.0045) {
                    crack += wn * Math.exp(-tc * 950.0) * p.crackGain * 0.35;
                }
            }

            // Sub-bass chest thump
            double subEnv = Math.exp(-t * p.subDecay * varDecay);
            double subFreq = p.subEndHz + (p.subStartHz - p.subEndHz) * Math.exp(-t * 28.0);
            subPhase += 2.0 * Math.PI * subFreq * varPitch / SAMPLE_RATE;
            double sub = (Math.sin(subPhase) + 0.25 * Math.sin(subPhase * 2.0)) * subEnv * p.subGain;

            // Bore / chamber metallic resonance excited by the blast impulse
            double excite = (fried * 0.7 + wn * Math.exp(-t * 48.0) * 0.65);
            double res = (bore1.process(excite) * 0.65 + bore2.process(excite) * 0.42) * p.boreGain;

            // Optional suppressed gas "chuff" air hiss
            double chuff = 0.0;
            if (p.suppressed) {
                double chEnv = (t < 0.006 ? t / 0.006 : Math.exp(-(t - 0.006) * 28.0));
                chuff = pn * chEnv * 0.58;
            }

            // Optional electromagnetic rail/coilgun transient (Valen-X, Spectre, Chronos)
            double coil = 0.0;
            if (p.coilPulse && t < 0.14) {
                double cFreq = 3200.0 * Math.exp(-t * 36.0) + 190.0;
                coilPhase += 2.0 * Math.PI * cFreq / SAMPLE_RATE;
                double cEnv = Math.exp(-t * 26.0);
                coil = (Math.sin(coilPhase) * 0.55 + Math.sin(coilPhase * 1.98) * 0.25) * cEnv * 0.45;
            }

            // Outdoor reverb tail (starts slightly after blast to preserve initial crack)
            double tailGate = t < 0.008 ? t / 0.008 : 1.0;
            double tailEnv = Math.exp(-t * p.tailDecay) * tailGate;
            double tail = tailHp.process(tailLp.process((pn * 0.78 + wn * 0.25) * tailEnv)) * p.tailGain;

            dry[i] = (fried * (p.suppressed ? 0.35 : 0.90))
                    + body * 1.05
                    + crack
                    + sub
                    + res
                    + chuff
                    + coil
                    + tail;
        }

        // Layer 5: Mechanical weapon cycling (bolt / slide / pump rack / bolt throw / belt rattle)
        int mechStart = (int) (p.mechDelayMs * 0.001 * SAMPLE_RATE * (0.94 + rnd.nextDouble() * 0.12));
        addMechanicalAction(dry, rnd, mechStart, p.mechGain, p.mechStyle);

        // Layer 6: Delayed brass shell casing clink bouncing on concrete
        if (p.shellDelayMs > 0f && p.shellGain > 0f) {
            int shellStart = (int) (p.shellDelayMs * 0.001 * SAMPLE_RATE * (0.86 + rnd.nextDouble() * 0.28));
            addShellClink(dry, rnd, shellStart, p.shellGain);
        }

        // Layer 7: Multi-tap urban concrete slapback reflections
        double[] wet = dry.clone();
        int[] tapMs = {24, 51, 88, 134, 198};
        double[] tapGains = p.suppressed
                ? new double[]{0.10, 0.05, 0.025, 0.01, 0.0}
                : new double[]{0.24, 0.17, 0.12, 0.08, 0.045};
        double tapScale = p.tailGain * 1.45;
        Biquad slapLp = new Biquad();
        slapLp.setupLowPass(p.suppressed ? 1100.0 : 2100.0, 0.707, SAMPLE_RATE);
        for (int i = 0; i < n; i++) {
            double echo = 0.0;
            for (int k = 0; k < tapMs.length; k++) {
                int d = (tapMs[k] * SAMPLE_RATE) / 1000;
                if (i >= d) echo += dry[i - d] * tapGains[k];
            }
            wet[i] += slapLp.process(echo) * Math.min(1.0, tapScale);
        }

        // Layer 8: Parallel compression + analog microphone soft-clip saturation + normalization
        return masterAndLimit(wet, p.drive, p.targetPeak);
    }

    private static void addMechanicalAction(double[] buf, Random rnd, int start, float gain, float style) {
        if (start <= 0 || start >= buf.length - 200 || gain <= 0f) return;
        int st = Math.round(style);
        if (st == 0) {
            // Crisp AR/SMG bolt carrier cycle
            addMetalClack(buf, rnd, start, 0.018f, 2100f, 3400f, gain * 0.75f);
            addMetalClack(buf, rnd, start + ms(22), 0.022f, 1650f, 2850f, gain * 0.90f);
        } else if (st == 1) {
            // Heavy pistol / DMR slide snap
            addMetalClack(buf, rnd, start, 0.022f, 1950f, 3800f, gain * 0.85f);
            addMetalClack(buf, rnd, start + ms(32), 0.026f, 1380f, 2950f, gain);
        } else if (st == 2) {
            // Iconic 12-gauge shotgun pump rack: CHK-CHK!
            addMetalScrape(buf, rnd, start, 0.095f, 1450f, gain * 0.72f);
            addMetalClack(buf, rnd, start + ms(92), 0.032f, 1020f, 2400f, gain * 0.95f);
            addMetalScrape(buf, rnd, start + ms(145), 0.085f, 1820f, gain * 0.68f);
            addMetalClack(buf, rnd, start + ms(225), 0.036f, 1280f, 2750f, gain * 1.15f);
        } else if (st == 3) {
            // Heavy sniper bolt-action throw: lift -> pull back -> push forward -> lock
            addMetalClack(buf, rnd, start, 0.028f, 1480f, 2850f, gain * 0.72f);
            addMetalScrape(buf, rnd, start + ms(38), 0.095f, 1680f, gain * 0.65f);
            addMetalClack(buf, rnd, start + ms(175), 0.030f, 1320f, 2600f, gain * 0.82f);
            addMetalScrape(buf, rnd, start + ms(210), 0.080f, 1950f, gain * 0.60f);
            addMetalClack(buf, rnd, start + ms(295), 0.034f, 1120f, 2420f, gain * 1.05f);
        } else {
            // Belt-fed LMG metallic feed-tray clatter
            addMetalClack(buf, rnd, start, 0.018f, 2450f, 4100f, gain * 0.70f);
            addMetalClack(buf, rnd, start + ms(19), 0.022f, 1780f, 3250f, gain * 0.88f);
            addMetalClack(buf, rnd, start + ms(41), 0.015f, 2900f, 4700f, gain * 0.55f);
        }
    }

    private static void addShellClink(double[] buf, Random rnd, int start, float gain) {
        // Primary drop + 2 smaller bounces
        int[] offsets = {0, ms(82 + rnd.nextInt(28)), ms(142 + rnd.nextInt(24))};
        float[] scales = {1.0f, 0.55f, 0.28f};
        double f1 = 4400.0 + rnd.nextDouble() * 1400.0;
        double f2 = f1 * (1.42 + rnd.nextDouble() * 0.14);
        for (int b = 0; b < offsets.length; b++) {
            int pos = start + offsets[b];
            int len = ms(45);
            for (int i = 0; i < len && pos + i < buf.length; i++) {
                double t = (double) i / SAMPLE_RATE;
                double env = Math.exp(-t * 95.0);
                double ping = Math.sin(2.0 * Math.PI * f1 * t) * 0.62
                        + Math.sin(2.0 * Math.PI * f2 * t) * 0.38;
                buf[pos + i] += ping * env * gain * scales[b];
            }
        }
    }

    private static short[] renderReload(Random rnd) {
        int n = ms(920);
        double[] buf = new double[n];
        // 1. Mag release click
        addMetalClack(buf, rnd, ms(25), 0.026f, 2200f, 3600f, 0.55f);
        // 2. Mag slide out scrape
        addMetalScrape(buf, rnd, ms(95), 0.12f, 1300f, 0.38f);
        // 3. New mag slide in & firm palm-slap lock
        addMetalScrape(buf, rnd, ms(360), 0.11f, 1550f, 0.42f);
        addMetalClack(buf, rnd, ms(470), 0.042f, 820f, 2150f, 0.85f);
        // 4. Charging handle / bolt rack!
        addMetalScrape(buf, rnd, ms(620), 0.095f, 1780f, 0.48f);
        addMetalClack(buf, rnd, ms(715), 0.036f, 1250f, 2950f, 0.92f);
        addMetalClack(buf, rnd, ms(785), 0.040f, 1080f, 2550f, 0.88f);
        return masterAndLimit(buf, 1.8f, 0.86f);
    }

    private static short[] renderFootstep(Random rnd, int variant) {
        int n = ms(135);
        double[] buf = new double[n];
        double pitch = 0.90 + rnd.nextDouble() * 0.22;
        Biquad gritBp = new Biquad();
        gritBp.setupBandPass((1400.0 + variant * 180.0) * pitch, 0.9, SAMPLE_RATE);
        Biquad thudLp = new Biquad();
        thudLp.setupLowPass(260.0 * pitch, 0.8, SAMPLE_RATE);
        PinkNoise pink = new PinkNoise(rnd);
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double thudEnv = Math.exp(-t * 36.0);
            double thud = Math.sin(2.0 * Math.PI * (88.0 - t * 210.0) * t * pitch) * thudEnv * 0.65;
            double gritEnv = (t < 0.012 ? t / 0.012 : Math.exp(-(t - 0.012) * 30.0));
            double grit = gritBp.process(rnd.nextDouble() * 2.0 - 1.0) * gritEnv * 0.50;
            double heel = thudLp.process(pink.next()) * Math.exp(-t * 28.0) * 0.40;
            buf[i] = thud + grit + heel;
        }
        return masterAndLimit(buf, 1.3f, 0.58f);
    }

    private static short[] renderHitMarker(Random rnd) {
        int n = ms(58);
        double[] buf = new double[n];
        Biquad bp = new Biquad();
        bp.setupBandPass(2850.0, 2.2, SAMPLE_RATE);
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double env = Math.exp(-t * 85.0);
            double tick = bp.process(rnd.nextDouble() * 2.0 - 1.0) * 0.7
                    + Math.sin(2.0 * Math.PI * 1950.0 * t) * 0.45;
            buf[i] = tick * env;
        }
        return masterAndLimit(buf, 1.4f, 0.65f);
    }

    private static short[] renderHeadshot(Random rnd) {
        int n = ms(195);
        double[] buf = new double[n];
        // Ballistic helmet crunch + gratifying high metallic ding
        addMetalClack(buf, rnd, 0, 0.025f, 1200f, 3400f, 0.90f);
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double env = Math.exp(-t * 22.0);
            double ding = Math.sin(2.0 * Math.PI * 1680.0 * t) * 0.55
                    + Math.sin(2.0 * Math.PI * 2520.0 * t) * 0.35
                    + Math.sin(2.0 * Math.PI * 3360.0 * t) * 0.15;
            buf[i] += ding * env * 0.65;
        }
        return masterAndLimit(buf, 1.5f, 0.85f);
    }

    private static short[] renderMetalImpact(Random rnd, int variant) {
        int n = ms(210);
        double[] buf = new double[n];
        addMetalClack(buf, rnd, 0, 0.024f, 1650f, 3900f, 0.80f);
        // Subtle supersonic ricochet zip
        double f0 = 2600.0 + variant * 350.0 + rnd.nextDouble() * 400.0;
        double f1 = 920.0 + rnd.nextDouble() * 320.0;
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double env = Math.exp(-t * 16.0);
            double f = f1 + (f0 - f1) * Math.exp(-t * 14.0);
            phase += 2.0 * Math.PI * f / SAMPLE_RATE;
            buf[i] += Math.sin(phase) * env * 0.28;
        }
        return masterAndLimit(buf, 1.6f, 0.72f);
    }

    private static short[] renderUiClick(Random rnd) {
        int n = ms(42);
        double[] buf = new double[n];
        addMetalClack(buf, rnd, 0, 0.014f, 1800f, 3100f, 0.55f);
        return masterAndLimit(buf, 1.1f, 0.48f);
    }

    private static short[] toneSweep(float dur, float f0, float f1, float gain) {
        int n = (int) (SAMPLE_RATE * dur);
        short[] out = new short[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / n;
            float env = (1f - t) * (t < 0.08f ? t / 0.08f : 1f);
            double f = f0 + (f1 - f0) * t;
            phase += 2.0 * Math.PI * f / SAMPLE_RATE;
            out[i] = (short) Math.max(-32760, Math.min(32760, Math.sin(phase) * env * gain * 26000));
        }
        return out;
    }

    private static short[] dualChime(float dur, float f0, float f1, float gain) {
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

    private static short[] fanfare(boolean win) {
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

    private static void addMetalClack(double[] buf, Random rnd, int start, float durSec,
                                      float f1, float f2, float gain) {
        int len = Math.max(16, (int) (durSec * SAMPLE_RATE));
        Biquad bp = new Biquad();
        bp.setupBandPass((f1 + f2) * 0.5, 2.2, SAMPLE_RATE);
        for (int i = 0; i < len && start + i < buf.length; i++) {
            double t = (double) i / SAMPLE_RATE;
            double env = Math.exp(-t / (durSec * 0.28));
            double hit = Math.sin(2.0 * Math.PI * f1 * t) * 0.38
                    + Math.sin(2.0 * Math.PI * f2 * t) * 0.28
                    + bp.process(rnd.nextDouble() * 2.0 - 1.0) * 0.75;
            buf[start + i] += hit * env * gain;
        }
    }

    private static void addMetalScrape(double[] buf, Random rnd, int start, float durSec,
                                       float centerHz, float gain) {
        int len = Math.max(32, (int) (durSec * SAMPLE_RATE));
        Biquad bp = new Biquad();
        bp.setupBandPass(centerHz, 2.6, SAMPLE_RATE);
        for (int i = 0; i < len && start + i < buf.length; i++) {
            double u = (double) i / len;
            double env = Math.sin(Math.PI * u);
            double mod = 0.65 + 0.35 * Math.sin(2.0 * Math.PI * 52.0 * i / SAMPLE_RATE);
            buf[start + i] += bp.process(rnd.nextDouble() * 2.0 - 1.0) * env * mod * gain;
        }
    }

    private static short[] masterAndLimit(double[] buf, float drive, float targetPeak) {
        // Remove DC offset and find raw peak
        double mean = 0.0;
        for (double v : buf) mean += v;
        mean /= buf.length;
        double peak = 1e-6;
        for (int i = 0; i < buf.length; i++) {
            buf[i] -= mean;
            double a = Math.abs(buf[i]);
            if (a > peak) peak = a;
        }
        // Pre-normalize into analog saturator so soft-clip behavior is consistent across weapons
        double preScale = 1.0 / peak;
        short[] out = new short[buf.length];
        double outPeak = 1e-6;
        double[] sat = new double[buf.length];
        for (int i = 0; i < buf.length; i++) {
            double x = buf[i] * preScale;
            // Parallel blend: clean dynamic peak + dense analog-saturated body
            double s = Math.tanh(x * drive) / Math.tanh(drive);
            double mixed = x * 0.52 + s * 0.48;
            // Gentle 2ms end fade to eliminate any truncation click
            int rem = buf.length - 1 - i;
            if (rem < 90) mixed *= (double) rem / 90.0;
            sat[i] = mixed;
            double a = Math.abs(mixed);
            if (a > outPeak) outPeak = a;
        }
        double finalGain = (targetPeak / outPeak) * 32000.0;
        for (int i = 0; i < buf.length; i++) {
            out[i] = (short) Math.max(-32760, Math.min(32760, sat[i] * finalGain));
        }
        return out;
    }

    private static int ms(int milliseconds) {
        return (milliseconds * SAMPLE_RATE) / 1000;
    }

    /** RBJ Audio EQ Cookbook Biquad filter for realistic spectral shaping. */
    private static final class Biquad {
        double b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0;
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;

        void setupLowPass(double freq, double q, int sr) {
            double f = Math.max(20.0, Math.min(sr * 0.45, freq));
            double w0 = 2.0 * Math.PI * f / sr;
            double cw = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * Math.max(0.1, q));
            double a0 = 1.0 + alpha;
            b0 = ((1.0 - cw) * 0.5) / a0;
            b1 = (1.0 - cw) / a0;
            b2 = b0;
            a1 = (-2.0 * cw) / a0;
            a2 = (1.0 - alpha) / a0;
        }

        void setupHighPass(double freq, double q, int sr) {
            double f = Math.max(20.0, Math.min(sr * 0.45, freq));
            double w0 = 2.0 * Math.PI * f / sr;
            double cw = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * Math.max(0.1, q));
            double a0 = 1.0 + alpha;
            b0 = ((1.0 + cw) * 0.5) / a0;
            b1 = -(1.0 + cw) / a0;
            b2 = b0;
            a1 = (-2.0 * cw) / a0;
            a2 = (1.0 - alpha) / a0;
        }

        void setupBandPass(double freq, double q, int sr) {
            double f = Math.max(30.0, Math.min(sr * 0.45, freq));
            double w0 = 2.0 * Math.PI * f / sr;
            double cw = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * Math.max(0.1, q));
            double a0 = 1.0 + alpha;
            b0 = alpha / a0;
            b1 = 0.0;
            b2 = -alpha / a0;
            a1 = (-2.0 * cw) / a0;
            a2 = (1.0 - alpha) / a0;
        }

        double process(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }
    }

    /** Paul Kellet economy pink-noise generator for natural air/gas body & reverb tail. */
    private static final class PinkNoise {
        private final Random rnd;
        private double b0, b1, b2, b3, b4, b5, b6;

        PinkNoise(Random rnd) {
            this.rnd = rnd;
        }

        double next() {
            double white = rnd.nextDouble() * 2.0 - 1.0;
            b0 = 0.99886 * b0 + white * 0.0555179;
            b1 = 0.99332 * b1 + white * 0.0750759;
            b2 = 0.96900 * b2 + white * 0.1538520;
            b3 = 0.86650 * b3 + white * 0.3104856;
            b4 = 0.55000 * b4 + white * 0.5329522;
            b5 = -0.7616 * b5 - white * 0.0168980;
            double out = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.15;
            b6 = white * 0.115926;
            return out;
        }
    }
}
