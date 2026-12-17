// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketMechanicalShutter.java
// Java / Android API 26+ / Procedural 16-bit 44.1 kHz PCM Mechanical Camera Shutter Sound Engine

package app.zaxor.extension.locket;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 100% Non-Root, zero-asset procedural mechanical camera shutter sound synthesizer.
 *
 * <p>Synthesizes realistic 16-bit 44.1 kHz mono PCM impulse bursts modeled after three legendary
 * analog film bodies (Leica M6 cloth focal-plane shutter, Nikon F3 titanium SLR mirror-slap, and
 * Polaroid SX-70 instant shutter + motor-eject whirr) without bundling external audio resources.
 *
 * <p>The sound plays when the shutter is pressed. {@link LocketPatchFeature#FORCE_SILENT_SHUTTER} only mutes
 * Locket's own click and is on by default, so it does not stop this sound, which the user turns on separately;
 * the phone's silent and vibrate modes do.
 */
@SuppressWarnings("unused")
public final class LocketMechanicalShutter {

    public static final String PROFILE_LEICA_M6 = "leica_m6";
    public static final String PROFILE_NIKON_F3 = "nikon_f3";
    public static final String PROFILE_POLAROID_SX70 = "polaroid_sx70";
    public static final String PROFILE_OFF = "off";

    public static final int SAMPLE_RATE_HZ = 44_100;

    /** One press is heard once, also when a second hook reports the same shot. */
    static final long PRESS_WINDOW_MS = 1200L;
    /** Photo processing only plays the sound when no press was heard shortly before, e.g. a flash photo. */
    static final long LATE_WINDOW_MS = 5000L;

    private static final Object LOCK = new Object();
    private static long lastPlayedMs = Long.MIN_VALUE / 2;

    private static final ExecutorService AUDIO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LocketMechanicalShutter");
        t.setDaemon(true);
        return t;
    });
    private static final ScheduledExecutorService RELEASE_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "LocketMechanicalShutterRelease");
        t.setDaemon(true);
        return t;
    });

    private LocketMechanicalShutter() {
    }

    public static boolean isFeatureActive() {
        return !LocketPatchesSettings.isPaused()
                && LocketPatchesSettings.isApplied(LocketPatchFeature.MECHANICAL_SHUTTER_SOUND)
                && LocketPatchesSettings.isActive(LocketPatchFeature.MECHANICAL_SHUTTER_SOUND);
    }

    public static String normalizeProfile(String raw) {
        if (raw == null) {
            return PROFILE_LEICA_M6;
        }
        String norm = raw.trim().toLowerCase(Locale.US);
        if (PROFILE_LEICA_M6.equals(norm)
                || PROFILE_NIKON_F3.equals(norm)
                || PROFILE_POLAROID_SX70.equals(norm)
                || PROFILE_OFF.equals(norm)) {
            return norm;
        }
        return PROFILE_LEICA_M6;
    }

    public static int clampVolumePct(int pct) {
        return Math.max(0, Math.min(100, pct));
    }

    /** Called when the shutter is pressed for a photo; any thread. */
    public static void onShutterPressed() {
        play(PRESS_WINDOW_MS, "press");
    }

    /** Called while a photo is processed: plays only when the press itself was not heard. */
    public static void playShutterIfEnabled(Context context) {
        play(LATE_WINDOW_MS, "capture");
    }

    private static void play(long windowMs, String source) {
        if (!isFeatureActive()) {
            return;
        }
        String profile = normalizeProfile(
                LocketPatchesSettings.getOptionString(LocketPatchOption.SHUTTER_SOUND_PROFILE));
        int volumePct = clampVolumePct(
                LocketPatchesSettings.getOptionInt(LocketPatchOption.SHUTTER_SOUND_VOLUME_PCT));
        if (PROFILE_OFF.equals(profile) || volumePct <= 0) {
            return;
        }
        if (!claim(SystemClock.uptimeMillis(), windowMs)) {
            return;
        }
        if (isPhoneSilenced()) {
            LocketPatchesLogger.debug("MechShutter", "Phone is on silent or vibrate: no shutter sound");
            return;
        }
        playAsync(profile, volumePct, source);
    }

    /** {@code true} when no sound was played within {@code windowMs} before {@code nowMs}; then this one counts. */
    static boolean claim(long nowMs, long windowMs) {
        synchronized (LOCK) {
            if (nowMs - lastPlayedMs < windowMs) {
                return false;
            }
            lastPlayedMs = nowMs;
            return true;
        }
    }

    static void resetForTesting() {
        synchronized (LOCK) {
            lastPlayedMs = Long.MIN_VALUE / 2;
        }
    }

    private static boolean isPhoneSilenced() {
        Context context = LocketPatchesSettings.getAppContext();
        AudioManager audio = context != null ? context.getSystemService(AudioManager.class) : null;
        return audio != null && audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
    }

    /** Plays an immediate audition sample (used by the Settings preview button). */
    public static void playPreview(Context context, String profile, int volumePct) {
        String norm = normalizeProfile(profile);
        int vol = clampVolumePct(volumePct);
        if (PROFILE_OFF.equals(norm)) {
            norm = PROFILE_LEICA_M6;
        }
        if (vol <= 0) {
            vol = 75;
        }
        playAsync(norm, vol, "preview");
    }

    private static void playAsync(String profile, int volumePct, String source) {
        AUDIO_EXECUTOR.execute(() -> {
            AudioTrack track = null;
            try {
                short[] pcm = synthesizePcm(profile, volumePct);
                if (pcm.length == 0) {
                    return;
                }
                int byteLen = pcm.length * 2;
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                AudioFormat fmt = new AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build();
                track = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(fmt)
                        .setBufferSizeInBytes(byteLen)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
                // A static track reports STATE_NO_STATIC_DATA until its samples are written.
                if (track.getState() == AudioTrack.STATE_UNINITIALIZED) {
                    LocketPatchesLogger.warn("MechShutter", "Sound skipped: audio output not available");
                    return;
                }
                int written = track.write(pcm, 0, pcm.length);
                if (written <= 0 || track.getState() != AudioTrack.STATE_INITIALIZED) {
                    LocketPatchesLogger.warn("MechShutter", "Sound skipped: write returned " + written
                            + ", state " + track.getState());
                    return;
                }
                track.play();
                LocketPatchesLogger.debug("MechShutter",
                        "Played " + profile + " (" + volumePct + "%, " + source + ", " + pcm.length + " samples)");
                long durationMs = (long) ((pcm.length * 1000.0) / SAMPLE_RATE_HZ) + 75L;
                final AudioTrack toRelease = track;
                track = null;
                RELEASE_SCHEDULER.schedule(() -> {
                    try {
                        toRelease.stop();
                    } catch (Throwable ignored) {
                    }
                    try {
                        toRelease.release();
                    } catch (Throwable ignored) {
                    }
                }, durationMs, TimeUnit.MILLISECONDS);
            } catch (Throwable t) {
                LocketPatchesLogger.warn("MechShutter", "Playback skipped: " + t.getMessage());
            } finally {
                if (track != null) {
                    try {
                        track.stop();
                    } catch (Throwable ignored) {
                    }
                    try {
                        track.release();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    /**
     * Pure-JVM 16-bit 44.1 kHz mono PCM procedural synthesizer for mechanical film camera shutters.
     * Deterministic output across JVM/Android runs for reliable unit verification.
     */
    public static short[] synthesizePcm(String rawProfile, int rawVolumePct) {
        String profile = normalizeProfile(rawProfile);
        int volPct = clampVolumePct(rawVolumePct);
        if (PROFILE_OFF.equals(profile) || volPct <= 0) {
            return new short[0];
        }
        double gain = (volPct / 100.0) * 0.92;
        if (PROFILE_NIKON_F3.equals(profile)) {
            return synthNikonF3(gain);
        }
        if (PROFILE_POLAROID_SX70.equals(profile)) {
            return synthPolaroidSx70(gain);
        }
        return synthLeicaM6(gain);
    }

    /** Leica M6: whisper-crisp cloth focal-plane opening + closing curtain clicks (~115 ms). */
    private static short[] synthLeicaM6(double gain) {
        int n = (int) (SAMPLE_RATE_HZ * 0.115);
        short[] out = new short[n];
        long seed = 0x5EED1E1CAL;
        int secondCurtainStart = (int) (SAMPLE_RATE_HZ * 0.036);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE_HZ;
            seed = nextPrng(seed);
            double white = prngSigned(seed);

            // Opening cloth curtain impulse (0..22ms): tight high-mid mechanical tick + brass click.
            double env1 = Math.exp(-t / 0.0042);
            double sig1 = env1 * (0.52 * white
                    + 0.34 * Math.sin(2.0 * Math.PI * 1950.0 * t)
                    + 0.22 * Math.sin(2.0 * Math.PI * 4120.0 * t));

            // Closing curtain impulse at +36ms: slightly damped leather-padded snap.
            double sig2 = 0.0;
            if (i >= secondCurtainStart) {
                double t2 = (i - secondCurtainStart) / (double) SAMPLE_RATE_HZ;
                double env2 = Math.exp(-t2 / 0.0055);
                sig2 = env2 * (0.44 * white
                        + 0.30 * Math.sin(2.0 * Math.PI * 1480.0 * t2)
                        + 0.18 * Math.sin(2.0 * Math.PI * 3350.0 * t2));
            }

            // Subtle escapement mechanical tail (36..100ms).
            double tail = 0.04 * Math.exp(-t / 0.028) * Math.sin(2.0 * Math.PI * 820.0 * t);

            out[i] = toSample((sig1 + sig2 + tail) * gain);
        }
        return out;
    }

    /** Nikon F3: punchy titanium SLR mirror-slap, curtain snap, and mirror return (~190 ms). */
    private static short[] synthNikonF3(double gain) {
        int n = (int) (SAMPLE_RATE_HZ * 0.190);
        short[] out = new short[n];
        long seed = 0xF3B1C09AL;
        int curtainStart = (int) (SAMPLE_RATE_HZ * 0.022);
        int mirrorReturnStart = (int) (SAMPLE_RATE_HZ * 0.088);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE_HZ;
            seed = nextPrng(seed);
            double white = prngSigned(seed);

            // 1. SLR mirror flip-up thud (0..24ms): strong low-mid body resonance.
            double envFlip = Math.exp(-t / 0.0065);
            double flip = envFlip * (0.48 * Math.sin(2.0 * Math.PI * 340.0 * t)
                    + 0.35 * white
                    + 0.25 * Math.sin(2.0 * Math.PI * 1240.0 * t));

            // 2. Titanium foil focal-plane snap (+22ms): crisp metallic ring.
            double curtain = 0.0;
            if (i >= curtainStart) {
                double tc = (i - curtainStart) / (double) SAMPLE_RATE_HZ;
                double envC = Math.exp(-tc / 0.0050);
                curtain = envC * (0.50 * white
                        + 0.38 * Math.sin(2.0 * Math.PI * 2650.0 * tc)
                        + 0.24 * Math.sin(2.0 * Math.PI * 5200.0 * tc));
            }

            // 3. Mirror return slap (+88ms): deeper damped mechanical clack.
            double ret = 0.0;
            if (i >= mirrorReturnStart) {
                double tr = (i - mirrorReturnStart) / (double) SAMPLE_RATE_HZ;
                double envR = Math.exp(-tr / 0.0095);
                ret = envR * (0.42 * Math.sin(2.0 * Math.PI * 280.0 * tr)
                        + 0.32 * white
                        + 0.20 * Math.sin(2.0 * Math.PI * 1680.0 * tr));
            }

            out[i] = toSample((flip + curtain + ret) * gain);
        }
        return out;
    }

    /** Polaroid SX-70: sharp leaf shutter snap followed by rising film-ejection motor whirr (~340 ms). */
    private static short[] synthPolaroidSx70(double gain) {
        int n = (int) (SAMPLE_RATE_HZ * 0.340);
        short[] out = new short[n];
        long seed = 0x5770B01AL;
        int motorStart = (int) (SAMPLE_RATE_HZ * 0.052);
        double motorPhase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE_HZ;
            seed = nextPrng(seed);
            double white = prngSigned(seed);

            // 1. Crisp leaf shutter snap (0..22ms).
            double envSnap = Math.exp(-t / 0.0048);
            double snap = envSnap * (0.58 * white
                    + 0.32 * Math.sin(2.0 * Math.PI * 2200.0 * t)
                    + 0.20 * Math.sin(2.0 * Math.PI * 680.0 * t));

            // 2. Iconic electric roller ejection motor whirr (+52ms..330ms).
            double motor = 0.0;
            if (i >= motorStart) {
                double tm = (i - motorStart) / (double) SAMPLE_RATE_HZ;
                double motorDur = 0.275;
                if (tm < motorDur) {
                    double rampIn = Math.min(1.0, tm / 0.025);
                    double rampOut = Math.min(1.0, (motorDur - tm) / 0.040);
                    double envM = rampIn * rampOut;
                    // Rising gear pitch 420 Hz -> 560 Hz with harmonic buzz.
                    double freq = 420.0 + 140.0 * (tm / motorDur);
                    motorPhase += 2.0 * Math.PI * freq / SAMPLE_RATE_HZ;
                    double gear = 0.24 * Math.sin(motorPhase)
                            + 0.14 * Math.sin(2.0 * motorPhase)
                            + 0.09 * Math.sin(3.0 * motorPhase)
                            + 0.08 * white;
                    motor = envM * gear;
                }
            }

            out[i] = toSample((snap + motor) * gain);
        }
        return out;
    }

    private static long nextPrng(long state) {
        return (state * 6364136223846793005L) + 1442695040888963407L;
    }

    private static double prngSigned(long state) {
        int bits = (int) (state >>> 33);
        return (bits / (double) Integer.MAX_VALUE) * 2.0 - 1.0;
    }

    private static short toSample(double value) {
        double clamped = Math.max(-1.0, Math.min(1.0, value));
        return (short) Math.round(clamped * 32767.0);
    }
}
